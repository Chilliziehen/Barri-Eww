#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/CommandStream/CommandStreamCullMode.hpp"
#include "BarriEww/CommandStream/CommandStreamFrontFace.hpp"
#include "BarriEww/CommandStream/CommandStreamPrimitiveTopology.hpp"
#include "BarriEww/Vulkan/VulkanDescriptorMapping.hpp"
#include "BarriEww/Vulkan/VulkanImageMapping.hpp"

namespace BarriEww {
namespace {

constexpr std::uint32_t m_spirv_magic = 0x07230203u;

bool isValidSpirv(const std::uint32_t* words, std::size_t wordCount) noexcept {
    return words != nullptr && wordCount >= 5u && words[0] == m_spirv_magic;
}

} // namespace

std::expected<VkPipelineLayout, std::string_view> VulkanPipelineAllocator::createLayout(
    VkDescriptorSetLayout setLayout, std::uint32_t pushConstantByteCount,
    std::uint32_t pushConstantStageMask) {
    VkPushConstantRange pushConstantRange{};
    VkPipelineLayoutCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
    if (pushConstantByteCount != 0u) {
        const std::optional<VkShaderStageFlags> stageFlags =
            mapDescriptorStageMask(pushConstantStageMask);
        if (!stageFlags.has_value() || (pushConstantByteCount & 3u) != 0u) {
            return std::unexpected(
                "push constant range needs defined stages and a word aligned size");
        }
        pushConstantRange.stageFlags = stageFlags.value();
        pushConstantRange.offset = 0u;
        pushConstantRange.size = pushConstantByteCount;
        createInfo.pushConstantRangeCount = 1u;
        createInfo.pPushConstantRanges = &pushConstantRange;
    }
    if (setLayout != VK_NULL_HANDLE) {
        createInfo.setLayoutCount = 1u;
        createInfo.pSetLayouts = &setLayout;
    }
    const auto createdLayout = m_backend.createPipelineLayout(createInfo);
    if (!createdLayout.has_value()) {
        return std::unexpected(createdLayout.error());
    }
    return createdLayout.value();
}

std::expected<VulkanPipelineHandles, std::string_view>
VulkanPipelineAllocator::createGraphicsPipeline(const std::uint32_t* spirvWords,
                                                std::size_t vertexWordCount,
                                                const std::uint32_t* fragmentSpirvWords,
                                                std::size_t fragmentWordCount,
                                                const VulkanGraphicsPipelineRequest& request) {
    if (request.m_layout == VK_NULL_HANDLE) {
        return std::unexpected("graphics pipeline needs a pipeline layout");
    }
    if (!isValidSpirv(spirvWords, vertexWordCount)
        || !isValidSpirv(fragmentSpirvWords, fragmentWordCount)) {
        return std::unexpected("shader words are not a SPIR-V module");
    }
    const std::optional<VkPrimitiveTopology> topology = mapPrimitiveTopology(
        static_cast<CommandStreamPrimitiveTopology>(request.m_topology_code));
    const std::optional<VkCullModeFlags> cullMode = mapCullMode(
        static_cast<CommandStreamCullMode>(request.m_cull_mode_code));
    const std::optional<VkFrontFace> frontFace = mapFrontFace(
        static_cast<CommandStreamFrontFace>(request.m_front_face_code));
    const std::optional<VkCompareOp> depthCompare = mapCompareOperation(
        static_cast<CommandStreamCompareOperation>(request.m_depth_compare_code));
    const std::optional<VkSampleCountFlagBits> sampleCount =
        mapImageSampleCount(request.m_sample_count);
    if (!topology.has_value() || !cullMode.has_value() || !frontFace.has_value()
        || !depthCompare.has_value() || !sampleCount.has_value()
        || request.m_color_format_count > 8u) {
        return std::unexpected("graphics pipeline state is outside the neutral catalog");
    }
    std::array<VkPipelineColorBlendAttachmentState, 8> blendAttachments{};
    for (std::uint32_t slotIndex = 0u; slotIndex < request.m_color_format_count; ++slotIndex) {
        if (!buildColorBlendAttachment(
                static_cast<Rendering::Bindings::PipelineBlendPreset>(request.m_blend_preset_code),
                blendAttachments[slotIndex])) {
            return std::unexpected("blend preset is not encodable");
        }
    }
    std::array<VkDynamicState, 2> dynamicStates{};
    const std::uint32_t dynamicStateCount =
        buildDynamicStates(request.m_dynamic_state_mask, dynamicStates);
    if (request.m_dynamic_state_mask != 0u && dynamicStateCount == 0u) {
        return std::unexpected("dynamic state mask carries unknown bits");
    }

    VulkanPipelineHandles handles;
    VkShaderModuleCreateInfo vertexModuleInfo{};
    vertexModuleInfo.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
    vertexModuleInfo.codeSize = vertexWordCount * sizeof(std::uint32_t);
    vertexModuleInfo.pCode = spirvWords;
    const auto vertexModule = m_backend.createShaderModule(vertexModuleInfo);
    if (!vertexModule.has_value()) {
        return std::unexpected(vertexModule.error());
    }
    handles.m_vertex_shader = vertexModule.value();
    VkShaderModuleCreateInfo fragmentModuleInfo = vertexModuleInfo;
    fragmentModuleInfo.codeSize = fragmentWordCount * sizeof(std::uint32_t);
    fragmentModuleInfo.pCode = fragmentSpirvWords;
    const auto fragmentModule = m_backend.createShaderModule(fragmentModuleInfo);
    if (!fragmentModule.has_value()) {
        m_backend.destroyShaderModule(handles.m_vertex_shader);
        return std::unexpected(fragmentModule.error());
    }
    handles.m_fragment_shader = fragmentModule.value();

    std::array<VkPipelineShaderStageCreateInfo, 2> shaderStages{};
    shaderStages[0].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
    shaderStages[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
    shaderStages[0].module = handles.m_vertex_shader;
    shaderStages[0].pName = "main";
    shaderStages[1] = shaderStages[0];
    shaderStages[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
    shaderStages[1].module = handles.m_fragment_shader;

    VkPipelineVertexInputStateCreateInfo vertexInput{};
    vertexInput.sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
    VkPipelineInputAssemblyStateCreateInfo inputAssembly{};
    inputAssembly.sType = VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
    inputAssembly.topology = topology.value();
    VkPipelineViewportStateCreateInfo viewportState{};
    viewportState.sType = VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
    viewportState.viewportCount = 1u;
    viewportState.scissorCount = 1u;
    VkPipelineRasterizationStateCreateInfo rasterization{};
    rasterization.sType = VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
    rasterization.polygonMode = VK_POLYGON_MODE_FILL;
    rasterization.cullMode = cullMode.value();
    rasterization.frontFace = frontFace.value();
    rasterization.lineWidth = 1.0f;
    VkPipelineMultisampleStateCreateInfo multisample{};
    multisample.sType = VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
    multisample.rasterizationSamples = sampleCount.value();
    VkPipelineDepthStencilStateCreateInfo depthStencil{};
    depthStencil.sType = VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO;
    depthStencil.depthTestEnable = request.m_depth_test_enabled ? VK_TRUE : VK_FALSE;
    depthStencil.depthWriteEnable = request.m_depth_write_enabled ? VK_TRUE : VK_FALSE;
    depthStencil.depthCompareOp = depthCompare.value();
    VkPipelineColorBlendStateCreateInfo colorBlend{};
    colorBlend.sType = VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
    colorBlend.attachmentCount = request.m_color_format_count;
    colorBlend.pAttachments = blendAttachments.data();
    VkPipelineDynamicStateCreateInfo dynamicState{};
    dynamicState.sType = VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO;
    dynamicState.dynamicStateCount = dynamicStateCount;
    dynamicState.pDynamicStates = dynamicStates.data();
    VkPipelineRenderingCreateInfo renderingInfo{};
    renderingInfo.sType = VK_STRUCTURE_TYPE_PIPELINE_RENDERING_CREATE_INFO;
    renderingInfo.colorAttachmentCount = request.m_color_format_count;
    renderingInfo.pColorAttachmentFormats = request.m_color_formats.data();
    renderingInfo.depthAttachmentFormat = request.m_depth_format;
    renderingInfo.stencilAttachmentFormat =
        request.m_depth_format == VK_FORMAT_D24_UNORM_S8_UINT ? request.m_depth_format
                                                             : VK_FORMAT_UNDEFINED;
    VkGraphicsPipelineCreateInfo pipelineInfo{};
    pipelineInfo.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
    pipelineInfo.pNext = &renderingInfo;
    pipelineInfo.stageCount = 2u;
    pipelineInfo.pStages = shaderStages.data();
    pipelineInfo.pVertexInputState = &vertexInput;
    pipelineInfo.pInputAssemblyState = &inputAssembly;
    pipelineInfo.pViewportState = &viewportState;
    pipelineInfo.pRasterizationState = &rasterization;
    pipelineInfo.pMultisampleState = &multisample;
    pipelineInfo.pDepthStencilState = &depthStencil;
    pipelineInfo.pColorBlendState = &colorBlend;
    pipelineInfo.pDynamicState = &dynamicState;
    pipelineInfo.layout = request.m_layout;
    const auto createdPipeline = m_backend.createGraphicsPipeline(pipelineInfo);
    if (!createdPipeline.has_value()) {
        m_backend.destroyShaderModule(handles.m_vertex_shader);
        m_backend.destroyShaderModule(handles.m_fragment_shader);
        return std::unexpected(createdPipeline.error());
    }
    handles.m_pipeline = createdPipeline.value();
    handles.m_layout = request.m_layout;
    return handles;
}

void VulkanPipelineAllocator::destroyLayout(VkPipelineLayout pipelineLayout) noexcept {
    if (pipelineLayout != VK_NULL_HANDLE) {
        m_backend.destroyPipelineLayout(pipelineLayout);
    }
}

void VulkanPipelineAllocator::release(VulkanPipelineHandles& handles) noexcept {
    if (handles.m_pipeline != VK_NULL_HANDLE) {
        m_backend.destroyPipeline(handles.m_pipeline);
        handles.m_pipeline = VK_NULL_HANDLE;
    }
    if (handles.m_fragment_shader != VK_NULL_HANDLE) {
        m_backend.destroyShaderModule(handles.m_fragment_shader);
        handles.m_fragment_shader = VK_NULL_HANDLE;
    }
    if (handles.m_vertex_shader != VK_NULL_HANDLE) {
        m_backend.destroyShaderModule(handles.m_vertex_shader);
        handles.m_vertex_shader = VK_NULL_HANDLE;
    }
    if (handles.m_layout != VK_NULL_HANDLE) {
        m_backend.destroyPipelineLayout(handles.m_layout);
        handles.m_layout = VK_NULL_HANDLE;
    }
}

} // namespace BarriEww
