#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"

#include <catch2/catch_test_macros.hpp>

#include <array>
#include <cstdint>
#include <expected>
#include <string_view>

using namespace BarriEww;

namespace {

class FakePipelineBackend final : public VulkanPipelineBackend {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        LAYOUT = 1,
        VERTEX_MODULE = 2,
        FRAGMENT_MODULE = 3,
        PIPELINE = 4
    };

    explicit FakePipelineBackend(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) override {
        m_last_set_layout_count = createInfo.setLayoutCount;
        m_last_push_constant_range_count = createInfo.pushConstantRangeCount;
        if (createInfo.pushConstantRangeCount > 0u) {
            m_last_push_constant_stages = createInfo.pPushConstantRanges[0].stageFlags;
            m_last_push_constant_size = createInfo.pPushConstantRanges[0].size;
        }
        if (m_failure_point == FailurePoint::LAYOUT) {
            return std::unexpected("fake layout failure");
        }
        ++m_layout_count;
        return reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) override {
        ++m_module_count;
        m_last_module_byte_count = createInfo.codeSize;
        if ((m_failure_point == FailurePoint::VERTEX_MODULE && m_module_count == 1u)
            || (m_failure_point == FailurePoint::FRAGMENT_MODULE && m_module_count == 2u)) {
            return std::unexpected("fake module failure");
        }
        return reinterpret_cast<VkShaderModule>(
            static_cast<std::uintptr_t>(10u + m_module_count));
    }

    std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) override {
        ++m_pipeline_count;
        m_last_stage_count = createInfo.stageCount;
        m_last_layout = createInfo.layout;
        m_last_topology = createInfo.pInputAssemblyState->topology;
        m_last_cull_mode = createInfo.pRasterizationState->cullMode;
        m_last_front_face = createInfo.pRasterizationState->frontFace;
        m_last_depth_test = createInfo.pDepthStencilState->depthTestEnable;
        m_last_depth_write = createInfo.pDepthStencilState->depthWriteEnable;
        m_last_depth_compare = createInfo.pDepthStencilState->depthCompareOp;
        m_last_color_attachment_count = createInfo.pColorBlendState->attachmentCount;
        m_last_blend_enabled = createInfo.pColorBlendState->pAttachments[0].blendEnable;
        m_last_dynamic_state_count = createInfo.pDynamicState->dynamicStateCount;
        const auto* renderingInfo =
            static_cast<const VkPipelineRenderingCreateInfo*>(createInfo.pNext);
        if (renderingInfo != nullptr) {
            m_last_depth_format = renderingInfo->depthAttachmentFormat;
            m_last_color_format = renderingInfo->pColorAttachmentFormats[0];
        }
        if (m_failure_point == FailurePoint::PIPELINE) {
            return std::unexpected("fake pipeline failure");
        }
        return reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(2u));
    }

    void destroyPipeline(VkPipeline pipeline) noexcept override {
        (void) pipeline;
        ++m_destroy_pipeline_count;
    }

    void destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept override {
        (void) pipelineLayout;
        ++m_destroy_layout_count;
    }

    void destroyShaderModule(VkShaderModule shaderModule) noexcept override {
        (void) shaderModule;
        ++m_destroy_module_count;
    }

    std::uint32_t m_layout_count = 0u;
    std::uint32_t m_module_count = 0u;
    std::uint32_t m_pipeline_count = 0u;
    std::uint32_t m_destroy_pipeline_count = 0u;
    std::uint32_t m_destroy_layout_count = 0u;
    std::uint32_t m_destroy_module_count = 0u;
    std::uint32_t m_last_set_layout_count = 0u;
    std::uint32_t m_last_push_constant_range_count = 0u;
    VkShaderStageFlags m_last_push_constant_stages = 0u;
    std::uint32_t m_last_push_constant_size = 0u;
    std::uint32_t m_last_module_byte_count = 0u;
    std::uint32_t m_last_stage_count = 0u;
    VkPipelineLayout m_last_layout = VK_NULL_HANDLE;
    VkPrimitiveTopology m_last_topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
    VkCullModeFlags m_last_cull_mode = VK_CULL_MODE_NONE;
    VkFrontFace m_last_front_face = VK_FRONT_FACE_COUNTER_CLOCKWISE;
    VkBool32 m_last_depth_test = VK_FALSE;
    VkBool32 m_last_depth_write = VK_FALSE;
    VkCompareOp m_last_depth_compare = VK_COMPARE_OP_NEVER;
    std::uint32_t m_last_color_attachment_count = 0u;
    VkBool32 m_last_blend_enabled = VK_FALSE;
    std::uint32_t m_last_dynamic_state_count = 0u;
    VkFormat m_last_depth_format = VK_FORMAT_UNDEFINED;
    VkFormat m_last_color_format = VK_FORMAT_UNDEFINED;

private:
    FailurePoint m_failure_point;
};

std::array<std::uint32_t, 8> makeSpirv() {
    return {0x07230203u, 0x00010000u, 0u, 1u, 0u, 0u, 0u, 0u};
}

VulkanGraphicsPipelineRequest makeRequest(VkPipelineLayout layout) {
    VulkanGraphicsPipelineRequest request;
    request.m_layout = layout;
    request.m_topology_code = 4u;
    request.m_cull_mode_code = 3u;
    request.m_front_face_code = 1u;
    request.m_depth_compare_code = 4u;
    request.m_depth_test_enabled = true;
    request.m_depth_write_enabled = true;
    request.m_sample_count = 1u;
    request.m_depth_format = VK_FORMAT_D32_SFLOAT;
    request.m_color_formats[0] = VK_FORMAT_R8G8B8A8_UNORM;
    request.m_color_format_count = 1u;
    request.m_blend_preset_code = 1u;
    request.m_dynamic_state_mask = 3u;
    return request;
}

} // namespace

TEST_CASE("Pipeline mapping covers the neutral catalog") {
    REQUIRE(mapPrimitiveTopology(CommandStreamPrimitiveTopology::TriangleList).value()
            == VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
    REQUIRE(mapCullMode(CommandStreamCullMode::Back).value() == VK_CULL_MODE_BACK_BIT);
    REQUIRE(mapFrontFace(CommandStreamFrontFace::Clockwise).value() == VK_FRONT_FACE_CLOCKWISE);
    REQUIRE(mapCompareOperation(CommandStreamCompareOperation::LessOrEqual).value()
            == VK_COMPARE_OP_LESS_OR_EQUAL);
    REQUIRE_FALSE(mapPrimitiveTopology(static_cast<CommandStreamPrimitiveTopology>(99u))
                      .has_value());

    VkPipelineColorBlendAttachmentState blendAttachment{};
    REQUIRE(buildColorBlendAttachment(Rendering::Bindings::PipelineBlendPreset::DISABLED,
                                      blendAttachment));
    REQUIRE(blendAttachment.blendEnable == VK_FALSE);
    REQUIRE(buildColorBlendAttachment(Rendering::Bindings::PipelineBlendPreset::ADDITIVE,
                                      blendAttachment));
    REQUIRE(blendAttachment.blendEnable == VK_TRUE);
    REQUIRE(blendAttachment.dstColorBlendFactor == VK_BLEND_FACTOR_ONE);
    REQUIRE_FALSE(buildColorBlendAttachment(
        static_cast<Rendering::Bindings::PipelineBlendPreset>(9u), blendAttachment));

    std::array<VkDynamicState, 2> dynamicStates{};
    REQUIRE(buildDynamicStates(3u, dynamicStates) == 2u);
    REQUIRE(dynamicStates[0] == VK_DYNAMIC_STATE_VIEWPORT);
    REQUIRE(dynamicStates[1] == VK_DYNAMIC_STATE_SCISSOR);
    REQUIRE(buildDynamicStates(4u, dynamicStates) == 0u);
}

TEST_CASE("Pipeline allocator creates a layout with a push constant range") {
    FakePipelineBackend backend;
    VulkanPipelineAllocator allocator(backend);

    const auto layout = allocator.createLayout(
        reinterpret_cast<VkDescriptorSetLayout>(static_cast<std::uintptr_t>(5u)), 64u,
        Rendering::Bindings::m_stage_vertex | Rendering::Bindings::m_stage_fragment);

    REQUIRE(layout.has_value());
    REQUIRE(backend.m_last_set_layout_count == 1u);
    REQUIRE(backend.m_last_push_constant_range_count == 1u);
    REQUIRE(backend.m_last_push_constant_size == 64u);
    REQUIRE(backend.m_last_push_constant_stages
            == (VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT));
    REQUIRE_FALSE(allocator.createLayout(VK_NULL_HANDLE, 62u,
                                         Rendering::Bindings::m_stage_vertex)
                      .has_value());
}

TEST_CASE("Pipeline allocator creates shader modules and a dynamic rendering pipeline") {
    FakePipelineBackend backend;
    VulkanPipelineAllocator allocator(backend);
    const std::array<std::uint32_t, 8> vertexWords = makeSpirv();
    const std::array<std::uint32_t, 8> fragmentWords = makeSpirv();
    VulkanGraphicsPipelineRequest request = makeRequest(
        reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(1u)));

    auto handles = allocator.createGraphicsPipeline(
        vertexWords.data(), vertexWords.size(), fragmentWords.data(), fragmentWords.size(),
        request);

    REQUIRE(handles.has_value());
    REQUIRE(handles->m_vertex_shader
            == reinterpret_cast<VkShaderModule>(static_cast<std::uintptr_t>(11u)));
    REQUIRE(handles->m_fragment_shader
            == reinterpret_cast<VkShaderModule>(static_cast<std::uintptr_t>(12u)));
    REQUIRE(handles->m_pipeline
            == reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(2u)));
    REQUIRE(backend.m_last_module_byte_count == 8u * sizeof(std::uint32_t));
    REQUIRE(backend.m_last_stage_count == 2u);
    REQUIRE(backend.m_last_topology == VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
    REQUIRE(backend.m_last_cull_mode == VK_CULL_MODE_BACK_BIT);
    REQUIRE(backend.m_last_depth_test == VK_TRUE);
    REQUIRE(backend.m_last_depth_compare == VK_COMPARE_OP_LESS_OR_EQUAL);
    REQUIRE(backend.m_last_color_attachment_count == 1u);
    REQUIRE(backend.m_last_blend_enabled == VK_TRUE);
    REQUIRE(backend.m_last_dynamic_state_count == 2u);
    REQUIRE(backend.m_last_depth_format == VK_FORMAT_D32_SFLOAT);
    REQUIRE(backend.m_last_color_format == VK_FORMAT_R8G8B8A8_UNORM);

    allocator.release(handles.value());
    REQUIRE(backend.m_destroy_pipeline_count == 1u);
    REQUIRE(backend.m_destroy_module_count == 2u);
}

TEST_CASE("Pipeline allocator rolls back every failure path") {
    const std::array<std::uint32_t, 8> vertexWords = makeSpirv();
    const std::array<std::uint32_t, 8> fragmentWords = makeSpirv();
    const VulkanGraphicsPipelineRequest request = makeRequest(
        reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(1u)));

    SECTION("missing layout") {
        FakePipelineBackend backend;
        VulkanPipelineAllocator allocator(backend);
        VulkanGraphicsPipelineRequest noLayout = request;
        noLayout.m_layout = VK_NULL_HANDLE;
        REQUIRE_FALSE(allocator.createGraphicsPipeline(
                          vertexWords.data(), vertexWords.size(), fragmentWords.data(),
                          fragmentWords.size(), noLayout)
                          .has_value());
        REQUIRE(backend.m_module_count == 0u);
    }
    SECTION("not a SPIR-V module") {
        FakePipelineBackend backend;
        VulkanPipelineAllocator allocator(backend);
        const std::array<std::uint32_t, 8> invalidWords{};
        REQUIRE_FALSE(allocator.createGraphicsPipeline(
                          invalidWords.data(), invalidWords.size(), fragmentWords.data(),
                          fragmentWords.size(), request)
                          .has_value());
        REQUIRE(backend.m_module_count == 0u);
    }
    SECTION("fragment module fails and the vertex module is destroyed") {
        FakePipelineBackend backend(FakePipelineBackend::FailurePoint::FRAGMENT_MODULE);
        VulkanPipelineAllocator allocator(backend);
        REQUIRE_FALSE(allocator.createGraphicsPipeline(
                          vertexWords.data(), vertexWords.size(), fragmentWords.data(),
                          fragmentWords.size(), request)
                          .has_value());
        REQUIRE(backend.m_destroy_module_count == 1u);
        REQUIRE(backend.m_pipeline_count == 0u);
    }
    SECTION("pipeline creation fails and both modules are destroyed") {
        FakePipelineBackend backend(FakePipelineBackend::FailurePoint::PIPELINE);
        VulkanPipelineAllocator allocator(backend);
        REQUIRE_FALSE(allocator.createGraphicsPipeline(
                          vertexWords.data(), vertexWords.size(), fragmentWords.data(),
                          fragmentWords.size(), request)
                          .has_value());
        REQUIRE(backend.m_destroy_module_count == 2u);
    }
}
