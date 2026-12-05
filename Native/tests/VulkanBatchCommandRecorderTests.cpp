#include "BarriEww/Vulkan/VulkanBatchCommandRecorder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdio>

#include <cstdint>
#include <expected>
#include <optional>
#include <span>
#include <string_view>
#include <memory>
#include <vector>

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/CommandStream/CommandStreamCullMode.hpp"
#include "BarriEww/CommandStream/CommandStreamFrontFace.hpp"
#include "BarriEww/CommandStream/CommandStreamPrimitiveTopology.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingCommandLayout.hpp"

using namespace BarriEww;
using namespace BarriEww::Rendering;
using BarriEww::Rendering::Interoperability::BindingLayout;
using BarriEww::Rendering::Interoperability::FrameResourceEntry;
using BarriEww::Rendering::Interoperability::FrameResourceTable;
using BarriEww::Rendering::Interoperability::LayoutBinding;
using BarriEww::Rendering::Interoperability::PlanWindow;
using BarriEww::Rendering::Interoperability::RenderingEnqueueSections;
using BarriEww::Rendering::Interoperability::RenderingMaterialSections;
using BarriEww::Rendering::Interoperability::RenderingResourceSections;
using BarriEww::Rendering::Interoperability::SlotSelection;
using BarriEww::Rendering::Interoperability::CommandStream;
using BarriEww::Rendering::Interoperability::ImageDescription;
using BarriEww::Rendering::Interoperability::MaterialRequest;
using BarriEww::Rendering::Interoperability::MaterialTexture;
using BarriEww::Rendering::Interoperability::Pipeline;
using BarriEww::Rendering::Interoperability::RenderTask;
using BarriEww::Rendering::Interoperability::RenderingCommandLayout;
using BarriEww::Rendering::Interoperability::ResourceRequestDescription;
using BarriEww::Rendering::Interoperability::ResourceSlot;
using BarriEww::Rendering::Interoperability::Sampler;
using BarriEww::Rendering::Interoperability::ShaderBlob;
using BarriEww::Rendering::Foundation::ResourceRange;
using BarriEww::Rendering::Foundation::ResourceRangeKind;

namespace {

class FakeDescriptorBackend final : public VulkanDescriptorBackend {
public:
    explicit FakeDescriptorBackend(bool isFailing = false) : m_is_failing(isFailing) {
    }

    std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override {
        m_last_binding_count = createInfo.bindingCount;
        if (m_is_failing) {
            return std::unexpected("fake layout failure");
        }
        return reinterpret_cast<VkDescriptorSetLayout>(
            static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override {
        (void) createInfo;
        return reinterpret_cast<VkDescriptorPool>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override {
        (void) pool;
        (void) setLayout;
        return reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(3u));
    }

    void destroyPool(VkDescriptorPool pool) noexcept override {
        (void) pool;
        ++m_destroy_pool_count;
    }

    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override {
        (void) setLayout;
        ++m_destroy_layout_count;
    }

    void updateDescriptorSets(std::span<const VkWriteDescriptorSet> writes) override {
        for (const VkWriteDescriptorSet& write : writes) {
            DescriptorWrite observed;
            observed.m_binding_number = write.dstBinding;
            observed.m_array_element = write.dstArrayElement;
            observed.m_type = write.descriptorType;
            if (write.pImageInfo != nullptr && write.descriptorCount > 0u) {
                observed.m_sampler = write.pImageInfo->sampler;
                observed.m_image_view = write.pImageInfo->imageView;
                observed.m_image_layout = write.pImageInfo->imageLayout;
            }
            m_writes.push_back(observed);
        }
    }

    /** One descriptor write the backend was asked to apply. */
    struct DescriptorWrite {
        std::uint32_t m_binding_number = 0u;
        std::uint32_t m_array_element = 0u;
        VkDescriptorType m_type = VK_DESCRIPTOR_TYPE_MAX_ENUM;
        VkSampler m_sampler = VK_NULL_HANDLE;
        VkImageView m_image_view = VK_NULL_HANDLE;
        VkImageLayout m_image_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    };

    std::uint32_t m_last_binding_count = 0u;
    std::uint32_t m_destroy_pool_count = 0u;
    std::uint32_t m_destroy_layout_count = 0u;
    std::vector<DescriptorWrite> m_writes;

private:
    bool m_is_failing;
};

/** Fake sampler backend: hands out incrementing handles and counts destroy calls. */
class FakeSamplerBackend final : public VulkanSamplerBackend {
public:
    std::expected<VkSampler, std::string_view> createSampler(
        const VkSamplerCreateInfo& createInfo) override {
        m_last_create_info = createInfo;
        ++m_create_count;
        return reinterpret_cast<VkSampler>(static_cast<std::uintptr_t>(300u + m_create_count));
    }

    void destroySampler(VkSampler sampler) noexcept override {
        (void) sampler;
        ++m_destroy_count;
    }

    std::uint32_t m_create_count = 0u;
    std::uint32_t m_destroy_count = 0u;
    VkSamplerCreateInfo m_last_create_info{};
};

class FakeBackingAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override {
        (void) backingIdentifier;
        return std::nullopt;
    }

    std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override {
        /* Backing 2 is the depth attachment of the scope tests; backing 3 is the sampled texture. */
        if (backingIdentifier != 2u && backingIdentifier != 3u) {
            return std::nullopt;
        }
        VulkanImageHandles handles;
        handles.m_image = reinterpret_cast<VkImage>(
            static_cast<std::uintptr_t>(backingIdentifier == 2u ? 22u : 33u));
        return handles;
    }
};

class FakeCommandSink final : public RenderingCommandSink {
public:
    void cmdTransitionImageLayout(VkImage image, VkImageLayout oldLayout,
                                  VkImageLayout newLayout, VkImageAspectFlags aspectMask,
                                  std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
                                  std::uint32_t baseArrayLayer,
                                  std::uint32_t arrayLayerCount) noexcept override {
        (void) image;
        (void) aspectMask;
        (void) baseMipLevel;
        (void) mipLevelCount;
        (void) baseArrayLayer;
        (void) arrayLayerCount;
        if (m_transition_count == 0u) {
            m_first_old_layout = oldLayout;
            m_first_new_layout = newLayout;
        }
        ++m_transition_count;
        m_last_old_layout = oldLayout;
        m_last_new_layout = newLayout;
    }

    void cmdBeginRendering(const VkRenderingInfo& renderingInfo) noexcept override {
        (void) renderingInfo;
        ++m_begin_rendering_count;
    }

    void cmdEndRendering() noexcept override {
        ++m_end_rendering_count;
    }

    std::uint32_t m_begin_rendering_count = 0u;
    std::uint32_t m_transition_count = 0u;
    VkImageLayout m_first_old_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_first_new_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_last_old_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_last_new_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    std::uint32_t m_end_rendering_count = 0u;
    std::uint32_t m_copy_image_count = 0u;
    std::uint32_t m_pipeline_bind_count = 0u;
    VkPipeline m_last_pipeline = VK_NULL_HANDLE;
    std::uint32_t m_viewport_count = 0u;
    VkViewport m_last_viewport{};
    std::uint32_t m_scissor_count = 0u;
    VkRect2D m_last_scissor{};
    std::uint32_t m_draw_count = 0u;
    std::uint32_t m_last_draw_vertex_count = 0u;
    std::uint32_t m_last_draw_instance_count = 0u;


    void cmdClearDepthStencilImage(VkImage, VkImageLayout, float, std::uint32_t,
                                   VkImageAspectFlags, std::uint32_t, std::uint32_t,
                                   std::uint32_t, std::uint32_t) noexcept override {
        ++m_clear_count;
    }


    void cmdCopyImage(VkImage sourceImage, VkImageLayout sourceLayout, VkImage destinationImage,
                      VkImageLayout destinationLayout, VkImageAspectFlags aspectMask,
                      std::uint32_t sourceMipLevel, std::uint32_t sourceBaseArrayLayer,
                      std::uint32_t destinationMipLevel, std::uint32_t destinationBaseArrayLayer,
                      std::uint32_t layerCount, VkExtent3D extent) noexcept override {
        static_cast<void>(sourceImage);
        static_cast<void>(sourceLayout);
        static_cast<void>(destinationImage);
        static_cast<void>(destinationLayout);
        static_cast<void>(aspectMask);
        static_cast<void>(sourceMipLevel);
        static_cast<void>(sourceBaseArrayLayer);
        static_cast<void>(destinationMipLevel);
        static_cast<void>(destinationBaseArrayLayer);
        static_cast<void>(layerCount);
        static_cast<void>(extent);
        ++m_copy_image_count;
    }


    void cmdBindGraphicsPipeline(VkPipeline pipeline) noexcept override {
        ++m_pipeline_bind_count;
        m_last_pipeline = pipeline;
    }

    void cmdSetViewport(float x, float y, float width, float height, float minDepth,
                        float maxDepth) noexcept override {
        ++m_viewport_count;
        m_last_viewport = VkViewport{x, y, width, height, minDepth, maxDepth};
    }

    void cmdSetScissor(std::int32_t offsetX, std::int32_t offsetY, std::uint32_t width,
                       std::uint32_t height) noexcept override {
        ++m_scissor_count;
        m_last_scissor = VkRect2D{VkOffset2D{offsetX, offsetY}, VkExtent2D{width, height}};
    }

    void cmdDraw(std::uint32_t vertexCount, std::uint32_t instanceCount,
                 std::uint32_t firstVertex, std::uint32_t firstInstance) noexcept override {
        ++m_draw_count;
        m_last_draw_vertex_count = vertexCount;
        m_last_draw_instance_count = instanceCount;
    }

    void cmdClearColorImage(VkImage image, VkImageLayout imageLayout, const float* clearColor,
                            VkImageAspectFlags aspectMask, std::uint32_t baseMipLevel,
                            std::uint32_t mipLevelCount, std::uint32_t baseArrayLayer,
                            std::uint32_t arrayLayerCount) noexcept override {
        (void) image;
        (void) imageLayout;
        (void) clearColor;
        (void) aspectMask;
        (void) baseMipLevel;
        (void) mipLevelCount;
        (void) baseArrayLayer;
        (void) arrayLayerCount;
        ++m_color_clear_count;
    }

    void cmdPushConstants(VkPipelineLayout, VkShaderStageFlags, std::uint32_t,
                          std::span<const std::byte>) noexcept override {
    }

    void cmdBindDescriptorSets(VkPipelineBindPoint, VkPipelineLayout pipelineLayout,
                               VkDescriptorSet, std::uint32_t,
                               std::span<const std::uint32_t>) noexcept override {
        m_last_bound_layout = pipelineLayout;
        ++m_bind_count;
    }

    std::uint32_t m_bind_count = 0u;
    VkPipelineLayout m_last_bound_layout = VK_NULL_HANDLE;

    std::uint32_t m_clear_count = 0u;
    std::uint32_t m_color_clear_count = 0u;
};

class FakePipelineBackend final : public VulkanPipelineBackend {
public:
    std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) override {
        (void) createInfo;
        ++m_layout_count;
        return reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(7u));
    }

    std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) override {
        (void) createInfo;
        ++m_module_count;
        return reinterpret_cast<VkShaderModule>(
            static_cast<std::uintptr_t>(10u + m_module_count));
    }

    std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) override {
        /* The attachment formats only travel on the dynamic rendering link of the chain. */
        const VkBaseInStructure* link = static_cast<const VkBaseInStructure*>(createInfo.pNext);
        while (link != nullptr) {
            if (link->sType == VK_STRUCTURE_TYPE_PIPELINE_RENDERING_CREATE_INFO) {
                const auto* renderingInfo =
                    reinterpret_cast<const VkPipelineRenderingCreateInfo*>(link);
                m_last_color_format_count = renderingInfo->colorAttachmentCount;
                m_last_color_format = renderingInfo->colorAttachmentCount == 0u
                    ? VK_FORMAT_UNDEFINED
                    : renderingInfo->pColorAttachmentFormats[0];
                m_last_depth_format = renderingInfo->depthAttachmentFormat;
            }
            link = static_cast<const VkBaseInStructure*>(link->pNext);
        }
        ++m_pipeline_count;
        return reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(8u));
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
    std::uint32_t m_last_color_format_count = 0u;
    VkFormat m_last_color_format = VK_FORMAT_UNDEFINED;
    VkFormat m_last_depth_format = VK_FORMAT_UNDEFINED;
};

RenderingMaterialSections makeMaterialSections() {
    RenderingMaterialSections materials;
    BindingLayout layout;
    layout.m_layout_identifier = 9u;
    layout.m_interface_version = 2u;
    layout.m_binding_window = PlanWindow{0u, 1u};
    layout.m_push_constant_byte_count = 64u;
    layout.m_push_constant_stage_mask = 3u;
    materials.m_binding_layouts.push_back(layout);
    LayoutBinding layoutBinding;
    layoutBinding.m_set_number = 0u;
    layoutBinding.m_binding_number = 7u;
    layoutBinding.m_descriptor_kind = Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER;
    layoutBinding.m_descriptor_count = 1u;
    layoutBinding.m_stage_mask = Bindings::m_stage_fragment;
    layoutBinding.m_frequency = Bindings::BindingFrequency::MATERIAL;
    materials.m_layout_bindings.push_back(layoutBinding);
    return materials;
}

} // namespace

namespace {

void writeUint16(std::vector<std::byte>& bytes, std::size_t offset, std::uint16_t value) {
    bytes[offset] = static_cast<std::byte>(value & 0xFFu);
    bytes[offset + 1u] = static_cast<std::byte>((value >> 8u) & 0xFFu);
}

void writeUint32(std::vector<std::byte>& bytes, std::size_t offset, std::uint32_t value) {
    for (std::size_t byteIndex = 0u; byteIndex < 4u; ++byteIndex) {
        bytes[offset + byteIndex] =
            static_cast<std::byte>((value >> (8u * byteIndex)) & 0xFFu);
    }
}

RenderingMaterialSections makeFullMaterialSections(std::vector<std::byte>& dataBytes) {
    RenderingMaterialSections materials = makeMaterialSections();
    Pipeline pipeline;
    pipeline.m_pipeline_identifier = 31u;
    pipeline.m_shader_version = 3u;
    pipeline.m_layout_index = 0u;
    pipeline.m_kind = Bindings::m_pipeline_kind_graphics;
    pipeline.m_vertex_shader_blob_index = 0u;
    pipeline.m_fragment_shader_blob_index = 1u;
    pipeline.m_topology = CommandStreamPrimitiveTopology::TriangleList;
    pipeline.m_cull_mode = CommandStreamCullMode::Back;
    pipeline.m_front_face = CommandStreamFrontFace::CounterClockwise;
    pipeline.m_depth_compare = CommandStreamCompareOperation::LessOrEqual;
    pipeline.m_depth_test_enabled = true;
    pipeline.m_depth_write_enabled = true;
    pipeline.m_sample_count = 1u;
    pipeline.m_dynamic_state_mask = 3u;
    /* One colour attachment in neutral code 2 (B8G8R8A8) and no depth attachment. */
    pipeline.m_color_attachment_count = 1u;
    pipeline.m_color_formats[0] = 2u;
    pipeline.m_blend_modes[0] = 0u;
    materials.m_pipelines.push_back(pipeline);
    ShaderBlob vertexBlob;
    vertexBlob.m_blob_relative_offset = 0u;
    vertexBlob.m_byte_count = 20u;
    vertexBlob.m_content_version = 1u;
    vertexBlob.m_stage_mask = Bindings::m_stage_vertex;
    materials.m_shader_blobs.push_back(vertexBlob);
    ShaderBlob fragmentBlob = vertexBlob;
    fragmentBlob.m_blob_relative_offset = 20u;
    fragmentBlob.m_stage_mask = Bindings::m_stage_fragment;
    materials.m_shader_blobs.push_back(fragmentBlob);
    dataBytes.assign(40u, std::byte{0});
    writeUint32(dataBytes, 0u, 0x07230203u);
    writeUint32(dataBytes, 20u, 0x07230203u);
    return materials;
}

/**
 * The full material plus one material request for the given selection whose single texture is the
 * colour image {5, 4, 9}, sampled by a linear clamp-to-edge sampler.
 */
RenderingMaterialSections makeSampledMaterialSections(std::vector<std::byte>& dataBytes,
                                                      std::uint64_t selectionIdentifier) {
    RenderingMaterialSections materials = makeFullMaterialSections(dataBytes);
    MaterialRequest request;
    request.m_selection_identifier = selectionIdentifier;
    request.m_shader_version = 3u;
    request.m_interface_version = 2u;
    request.m_parameter_handle = Foundation::ResourceHandle{5u, 6u, 9u,
                                                           Foundation::ResourceKind::BUFFER};
    request.m_parameter_range = ResourceRange{Foundation::ResourceRangeKind::BUFFER_BYTES, 0u, 0u,
                                              0u, 0u, 0u, 0u, 16u};
    request.m_binding_layout_index = 0u;
    request.m_pipeline_index = 0u;
    request.m_texture_window = PlanWindow{0u, 1u};
    materials.m_material_requests.push_back(request);
    MaterialTexture texture;
    texture.m_channel_identifier = 1u;
    texture.m_texture_handle = Foundation::ResourceHandle{5u, 4u, 9u,
                                                          Foundation::ResourceKind::IMAGE};
    texture.m_texture_range = ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    texture.m_sampler_index = 0u;
    texture.m_layout_binding_number = 7u;
    texture.m_view_kind = Bindings::m_view_kind_image_two_dimensional;
    texture.m_element_index = 0u;
    materials.m_material_textures.push_back(texture);
    Sampler sampler;
    sampler.m_min_filter = Bindings::SamplerFilter::LINEAR;
    sampler.m_mag_filter = Bindings::SamplerFilter::LINEAR;
    sampler.m_address_u = Bindings::SamplerAddressMode::CLAMP_TO_EDGE;
    sampler.m_address_v = Bindings::SamplerAddressMode::CLAMP_TO_EDGE;
    sampler.m_address_w = Bindings::SamplerAddressMode::CLAMP_TO_EDGE;
    materials.m_samplers.push_back(sampler);
    return materials;
}

Rendering::Interoperability::SubmissionBatch makeSubmissionBatch(std::uint64_t batchIdentifier,
                                                                 std::uint64_t passIdentifier,
                                                                 std::uint32_t taskCount) {
    Rendering::Interoperability::SubmissionBatch batch;
    batch.m_batch_identifier = batchIdentifier;
    batch.m_pass_identifier = passIdentifier;
    batch.m_task_window.m_first_index = 0u;
    batch.m_task_window.m_item_count = taskCount;
    return batch;
}

/** Fake attachment factory: hands out incrementing handles and counts create/destroy pairs. */
class FakeAttachmentFactory final : public RenderingScopeAttachmentFactory {
public:
    explicit FakeAttachmentFactory(std::uintptr_t firstHandle) : m_next_handle(firstHandle) {
    }

    [[nodiscard]] std::expected<VkImageView, std::string_view> createImageView(
        VkImage image, VkFormat format, VkImageAspectFlags aspectMask,
        std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
        std::uint32_t baseArrayLayer, std::uint32_t arrayLayerCount) override {
        (void) image;
        (void) format;
        (void) aspectMask;
        (void) baseMipLevel;
        (void) mipLevelCount;
        (void) baseArrayLayer;
        (void) arrayLayerCount;
        ++m_create_count;
        return reinterpret_cast<VkImageView>(m_next_handle++);
    }

    void destroyImageView(VkImageView imageView) noexcept override {
        (void) imageView;
        ++m_destroy_count;
    }

    std::uintptr_t m_next_handle;
    std::uint32_t m_create_count = 0u;
    std::uint32_t m_destroy_count = 0u;
};

RenderingResourceSections makeImageResources() {
    RenderingResourceSections resources;
    ResourceRequestDescription imageRequest;
    imageRequest.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                               Foundation::ResourceKind::IMAGE};
    imageRequest.m_description_kind = 1u;
    imageRequest.m_description_index = 0u;
    resources.m_requests.push_back(imageRequest);
    ImageDescription imageDescription;
    imageDescription.m_format = 5u;
    imageDescription.m_width = 320u;
    imageDescription.m_height = 240u;
    imageDescription.m_depth = 1u;
    imageDescription.m_mipmap_level_count = 1u;
    imageDescription.m_layer_count = 1u;
    imageDescription.m_sample_count = 1u;
    imageDescription.m_dimension = Resources::ImageDimension::TWO_DIMENSIONAL;
    imageDescription.m_usage_mask = 4u | 256u;
    resources.m_image_descriptions.push_back(imageDescription);
    return resources;
}

/** Resources of the scope tests plus the colour image the sampled material reads (description 1). */
RenderingResourceSections makeSampledResources() {
    RenderingResourceSections resources = makeImageResources();
    ResourceRequestDescription textureRequest;
    textureRequest.m_resource_handle = Foundation::ResourceHandle{5u, 4u, 9u,
                                                                 Foundation::ResourceKind::IMAGE};
    textureRequest.m_description_kind = 1u;
    textureRequest.m_description_index = 1u;
    resources.m_requests.push_back(textureRequest);
    ImageDescription textureDescription = resources.m_image_descriptions.front();
    textureDescription.m_format = 1u; // R8G8B8A8_UNORM
    resources.m_image_descriptions.push_back(textureDescription);
    return resources;
}

} // namespace

TEST_CASE("Batch recorder materializes sets and pipelines then records commands") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    VulkanSlotObjects slotObjects;
    const RenderingResourceSections resources = makeImageResources();
    std::vector<std::byte> materialDataBytes;
    const RenderingMaterialSections materials = makeFullMaterialSections(materialDataBytes);

    RenderingEnqueueSections enqueue;
    SlotSelection bindingSlot;
    bindingSlot.m_selection_identifier = 400u;
    /* The plan identifier names the binding layout by identity (layout 9), never by position. */
    bindingSlot.m_plan_identifier = 9u;
    enqueue.m_binding_slots.push_back(bindingSlot);
    SlotSelection pipelineSlot;
    pipelineSlot.m_selection_identifier = 500u;
    pipelineSlot.m_plan_identifier = 31u;
    enqueue.m_pipeline_slots.push_back(pipelineSlot);
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    std::vector<std::byte> commandBytes(48u, std::byte{0});
    writeUint16(commandBytes, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(commandBytes, 4u, 48u);
    writeUint32(commandBytes, 8u, 0u);
    writeUint32(commandBytes, 12u, 7u);
    writeUint32(commandBytes, 16u, 0x3F800000u);
    writeUint32(commandBytes, 24u, 2u);
    writeUint32(commandBytes, 32u, 1u);
    writeUint32(commandBytes, 40u, 1u);
    enqueue.m_command_bytes = commandBytes;
    CommandStream stream;
    stream.m_command_blob_relative_offset = 0u;
    stream.m_byte_count = 48u;
    enqueue.m_command_streams.push_back(stream);
    RenderTask task;
    task.m_task_identifier = 1000u;
    task.m_pass_identifier = 7u;
    task.m_batch_identifier = 200u;
    task.m_command_stream_index = 0u;
    task.m_task_kind = RenderTask::m_kind_graphics;
    enqueue.m_render_tasks.push_back(task);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 1u));

    FrameResourceEntry entry;
    entry.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                         Foundation::ResourceKind::IMAGE};
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    FrameResourceTable table(1u, {entry});
    table.retainMaterialSections(
        std::make_shared<const RenderingMaterialSections>(materials), materialDataBytes);
    const VulkanBatchCommandRecorderInput recorderInput{
        table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
        slotObjects, &sink};
    VulkanBatchCommandRecorder recorder(recorderInput);

    const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);

    if (!recordResult.has_value()) {
        UNSCOPED_INFO("record error: " << recordResult.error());
    }
    REQUIRE(recordResult.has_value());
    REQUIRE(recorder.getMaterializedBindingCount() == 1u);
    REQUIRE(recorder.getMaterializedPipelineCount() == 1u);
    REQUIRE(descriptorBackend.m_last_binding_count == 1u);
    REQUIRE(pipelineBackend.m_pipeline_count == 1u);
    REQUIRE(pipelineBackend.m_module_count == 2u);
    /* Neutral code 2 must reach the device as B8G8R8A8, not as VkFormat number 2. */
    REQUIRE(pipelineBackend.m_last_color_format_count == 1u);
    REQUIRE(pipelineBackend.m_last_color_format == VK_FORMAT_B8G8R8A8_UNORM);
    REQUIRE(pipelineBackend.m_last_depth_format == VK_FORMAT_UNDEFINED);
    REQUIRE(slotObjects.m_descriptor_sets.count(400u) == 1u);
    REQUIRE(slotObjects.m_set_layouts_by_plan.count(9u) == 1u);
    REQUIRE(slotObjects.m_pipelines.count(500u) == 1u);
    REQUIRE(sink.m_clear_count == 1u);
}

TEST_CASE("Batch recorder writes sampled textures into the materialized set and moves them through "
          "the shader-read layout") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeSamplerBackend samplerBackend;
    VulkanSamplerAllocator samplerAllocator(samplerBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    FakeAttachmentFactory attachmentFactory(900u);
    VulkanSlotObjects slotObjects;
    const std::uint32_t colourAspectKey = static_cast<std::uint32_t>(VK_IMAGE_ASPECT_COLOR_BIT);
    VulkanImageStateCache stateCache;
    stateCache.record(3u, colourAspectKey, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    const RenderingResourceSections resources = makeSampledResources();
    std::vector<std::byte> materialDataBytes;
    const RenderingMaterialSections materials = makeSampledMaterialSections(materialDataBytes,
                                                                           400u);

    RenderingEnqueueSections enqueue;
    SlotSelection bindingSlot;
    bindingSlot.m_selection_identifier = 400u;
    bindingSlot.m_plan_identifier = 9u;
    enqueue.m_binding_slots.push_back(bindingSlot);
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    std::vector<std::byte> commandBytes(48u, std::byte{0});
    writeUint16(commandBytes, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(commandBytes, 4u, 48u);
    writeUint32(commandBytes, 8u, 0u);
    writeUint32(commandBytes, 12u, 7u);
    writeUint32(commandBytes, 16u, 0x3F800000u);
    writeUint32(commandBytes, 24u, 2u);
    writeUint32(commandBytes, 32u, 1u);
    writeUint32(commandBytes, 40u, 1u);
    enqueue.m_command_bytes = commandBytes;
    CommandStream stream;
    stream.m_command_blob_relative_offset = 0u;
    stream.m_byte_count = 48u;
    enqueue.m_command_streams.push_back(stream);
    RenderTask task;
    task.m_task_identifier = 1000u;
    task.m_pass_identifier = 7u;
    task.m_batch_identifier = 200u;
    task.m_command_stream_index = 0u;
    task.m_task_kind = RenderTask::m_kind_graphics;
    enqueue.m_render_tasks.push_back(task);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 1u));

    FrameResourceEntry depthEntry;
    depthEntry.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    depthEntry.m_backing_identifier = 2u;
    depthEntry.m_backing_generation = 1u;
    depthEntry.m_table_entry_identifier = 1u;
    FrameResourceEntry textureEntry;
    textureEntry.m_resource_handle = Foundation::ResourceHandle{5u, 4u, 9u,
                                                               Foundation::ResourceKind::IMAGE};
    textureEntry.m_resource_range = ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    textureEntry.m_format = 1u;
    textureEntry.m_backing_identifier = 3u;
    textureEntry.m_backing_generation = 1u;
    textureEntry.m_table_entry_identifier = 2u;
    FrameResourceTable table(1u, {depthEntry, textureEntry});
    table.retainMaterialSections(
        std::make_shared<const RenderingMaterialSections>(materials), materialDataBytes);
    {
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink, /*sinkFactory=*/nullptr, &attachmentFactory, &stateCache,
            &samplerAllocator};
        VulkanBatchCommandRecorder recorder(recorderInput);

        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        if (!recordResult.has_value()) {
            UNSCOPED_INFO("record error: " << recordResult.error());
        }
        REQUIRE(recordResult.has_value());
        REQUIRE(recorder.getMaterializedTextureCount() == 1u);
        REQUIRE(descriptorBackend.m_writes.size() == 1u);
        REQUIRE(descriptorBackend.m_writes[0].m_binding_number == 7u);
        REQUIRE(descriptorBackend.m_writes[0].m_array_element == 0u);
        REQUIRE(descriptorBackend.m_writes[0].m_type
                == VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
        REQUIRE(descriptorBackend.m_writes[0].m_image_layout
                == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        REQUIRE(descriptorBackend.m_writes[0].m_sampler
                == reinterpret_cast<VkSampler>(static_cast<std::uintptr_t>(301u)));
        REQUIRE(descriptorBackend.m_writes[0].m_image_view
                == reinterpret_cast<VkImageView>(static_cast<std::uintptr_t>(900u)));
        REQUIRE(attachmentFactory.m_create_count == 1u);
        REQUIRE(samplerBackend.m_create_count == 1u);
        REQUIRE(samplerBackend.m_last_create_info.minFilter == VK_FILTER_LINEAR);
        REQUIRE(samplerBackend.m_last_create_info.addressModeU
                == VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE);
        /* The texture leaves in the layout the cache recorded and comes back to it, around the
           commands that read it. */
        REQUIRE(sink.m_transition_count == 2u);
        REQUIRE(sink.m_first_old_layout == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        REQUIRE(sink.m_first_new_layout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        REQUIRE(sink.m_last_old_layout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        REQUIRE(sink.m_last_new_layout == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        REQUIRE(sink.m_clear_count == 1u);
        REQUIRE(stateCache.find(3u, colourAspectKey).value()
                == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        REQUIRE(samplerBackend.m_destroy_count == 0u);
        REQUIRE(attachmentFactory.m_destroy_count == 0u);
    }
    /* The recorder owned the view and the sampler; both go with it. */
    REQUIRE(samplerBackend.m_destroy_count == 1u);
    REQUIRE(attachmentFactory.m_destroy_count == 1u);
    REQUIRE(descriptorBackend.m_destroy_pool_count == 1u);
}

TEST_CASE("Batch recorder refuses sampled textures it cannot place") {
    const std::uint32_t colourAspectKey = static_cast<std::uint32_t>(VK_IMAGE_ASPECT_COLOR_BIT);
    const auto recordWith = [&](VulkanImageStateCache* stateCache,
                                VulkanSamplerAllocator* samplerAllocator, FakeCommandSink& sink,
                                std::uint32_t textureFormat) -> std::expected<void, std::string_view> {
        FakeDescriptorBackend descriptorBackend;
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakePipelineBackend pipelineBackend;
        VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
        FakeBackingAccess backingAccess;
        FakeAttachmentFactory attachmentFactory(900u);
        VulkanSlotObjects slotObjects;
        const RenderingResourceSections resources = makeSampledResources();
        std::vector<std::byte> materialDataBytes;
        const RenderingMaterialSections materials =
            makeSampledMaterialSections(materialDataBytes, 400u);
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        bindingSlot.m_plan_identifier = 9u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 0u));
        FrameResourceEntry textureEntry;
        textureEntry.m_resource_handle = Foundation::ResourceHandle{5u, 4u, 9u,
                                                                   Foundation::ResourceKind::IMAGE};
        textureEntry.m_resource_range = ResourceRange{
            Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
        textureEntry.m_format = textureFormat;
        textureEntry.m_backing_identifier = 3u;
        textureEntry.m_backing_generation = 1u;
        textureEntry.m_table_entry_identifier = 2u;
        FrameResourceTable table(1u, {textureEntry});
        table.retainMaterialSections(
            std::make_shared<const RenderingMaterialSections>(materials), materialDataBytes);
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink, nullptr, &attachmentFactory, stateCache, samplerAllocator};
        VulkanBatchCommandRecorder recorder(recorderInput);
        return recorder.recordBatch(200u, VK_NULL_HANDLE);
    };

    SECTION("a texture without a known layout is refused and never transitioned") {
        FakeSamplerBackend samplerBackend;
        VulkanSamplerAllocator samplerAllocator(samplerBackend);
        VulkanImageStateCache stateCache;
        FakeCommandSink sink;
        const auto recordResult = recordWith(&stateCache, &samplerAllocator, sink, 1u);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view("sampled texture has no known layout"));
        REQUIRE(sink.m_transition_count == 0u);
        REQUIRE(stateCache.find(3u, colourAspectKey) == std::nullopt);
    }
    SECTION("a texture whose entry carries no image format is refused") {
        FakeSamplerBackend samplerBackend;
        VulkanSamplerAllocator samplerAllocator(samplerBackend);
        VulkanImageStateCache stateCache;
        stateCache.record(3u, colourAspectKey, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        FakeCommandSink sink;
        const auto recordResult = recordWith(&stateCache, &samplerAllocator, sink, 0u);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view(
            "material texture names a resource that is not an image"));
        REQUIRE(sink.m_transition_count == 0u);
        REQUIRE(samplerBackend.m_create_count == 0u);
    }
    SECTION("a texture already shader-read needs no transition") {
        FakeSamplerBackend samplerBackend;
        VulkanSamplerAllocator samplerAllocator(samplerBackend);
        VulkanImageStateCache stateCache;
        stateCache.record(3u, colourAspectKey, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        FakeCommandSink sink;
        REQUIRE(recordWith(&stateCache, &samplerAllocator, sink, 1u).has_value());
        REQUIRE(sink.m_transition_count == 0u);
        REQUIRE(stateCache.find(3u, colourAspectKey).value()
                == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    }
    SECTION("without a sampler allocator nothing is written") {
        VulkanImageStateCache stateCache;
        stateCache.record(3u, colourAspectKey, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        FakeCommandSink sink;
        const auto recordResult = recordWith(&stateCache, nullptr, sink, 1u);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error().find("sampler") != std::string_view::npos);
        REQUIRE(sink.m_transition_count == 0u);
    }
}

TEST_CASE("Batch recorder reports missing material sections and allocation failures") {
    SECTION("binding slots without retained sections") {
        FakeDescriptorBackend descriptorBackend;
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakePipelineBackend pipelineBackend;
        VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        FrameResourceTable table(1u, {});
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view(
            "frame table retained no material sections"));
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
    }
    SECTION("binding slot names a layout the frame table does not retain") {
        FakeDescriptorBackend descriptorBackend;
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakePipelineBackend pipelineBackend;
        VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        bindingSlot.m_plan_identifier = 10u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        FrameResourceTable table(1u, {});
        table.retainMaterialSections(std::make_shared<const RenderingMaterialSections>(
                                         makeMaterialSections()),
                                     {});
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view(
            "binding slot names a layout outside the frame table"));
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
        REQUIRE(descriptorBackend.m_destroy_pool_count == 0u);
    }
    SECTION("pipeline slot names a pipeline the frame table does not retain") {
        FakeDescriptorBackend descriptorBackend;
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakePipelineBackend pipelineBackend;
        VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        std::vector<std::byte> materialDataBytes;
        const RenderingMaterialSections materials = makeFullMaterialSections(materialDataBytes);
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        bindingSlot.m_plan_identifier = 9u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        SlotSelection pipelineSlot;
        pipelineSlot.m_selection_identifier = 500u;
        pipelineSlot.m_plan_identifier = 32u;
        enqueue.m_pipeline_slots.push_back(pipelineSlot);
        FrameResourceTable table(1u, {});
        table.retainMaterialSections(
            std::make_shared<const RenderingMaterialSections>(materials), materialDataBytes);
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recordResult.error() == std::string_view(
            "pipeline slot names a pipeline outside the frame table"));
        /* The set materialized before the failure is released with the failed attempt. */
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
        REQUIRE(recorder.getMaterializedPipelineCount() == 0u);
        REQUIRE(slotObjects.m_descriptor_sets.empty());
        REQUIRE(descriptorBackend.m_destroy_pool_count == 1u);
        REQUIRE(pipelineBackend.m_pipeline_count == 0u);
    }
    SECTION("descriptor allocation fails and nothing is leaked") {
        FakeDescriptorBackend descriptorBackend(/*isFailing=*/true);
        VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
        FakePipelineBackend pipelineBackend;
        VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
        FakeBackingAccess backingAccess;
        FakeCommandSink sink;
        VulkanSlotObjects slotObjects;
        RenderingResourceSections resources;
        RenderingEnqueueSections enqueue;
        SlotSelection bindingSlot;
        bindingSlot.m_selection_identifier = 400u;
        bindingSlot.m_plan_identifier = 9u;
        enqueue.m_binding_slots.push_back(bindingSlot);
        FrameResourceTable table(1u, {});
        table.retainMaterialSections(std::make_shared<const RenderingMaterialSections>(
                                         makeMaterialSections()),
                                     {});
        const VulkanBatchCommandRecorderInput recorderInput{
            table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
            slotObjects, &sink};
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        REQUIRE_FALSE(recordResult.has_value());
        REQUIRE(recorder.getMaterializedBindingCount() == 0u);
        REQUIRE(slotObjects.m_descriptor_sets.empty());
        REQUIRE(descriptorBackend.m_destroy_layout_count == 0u);
    }
}

TEST_CASE("Batch recorder opens one dynamic rendering instance per batch scope") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    FakeAttachmentFactory attachmentFactory(900u);
    VulkanSlotObjects slotObjects;
    const RenderingResourceSections resources = makeImageResources();

    RenderingEnqueueSections enqueue;
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 0u));

    FrameResourceEntry entry;
    entry.m_resource_handle = imageSlot.m_resource_handle;
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    FrameResourceTable table(1u, {entry});
    Rendering::Interoperability::RenderingScopeDescription scope;
    scope.m_pass_identifier = 7u;
    scope.m_scope_identifier = 8u;
    scope.m_area_width = 16u;
    scope.m_area_height = 16u;
    scope.m_attachment_window.m_first_index = 0u;
    scope.m_attachment_window.m_item_count = 1u;
    Rendering::Interoperability::PassAttachmentDescription colorAttachment;
    colorAttachment.m_pass_identifier = 7u;
    colorAttachment.m_scope_identifier = 8u;
    colorAttachment.m_resource_handle = entry.m_resource_handle;
    colorAttachment.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    colorAttachment.m_attachment_slot = 0;
    colorAttachment.m_load_policy = Graph::AttachmentLoadPolicy::CLEAR;
    colorAttachment.m_clear_values = {0.25f, 0.5f, 0.75f, 1.0f};
    table.retainRenderScopes({scope}, {colorAttachment});

    const VulkanBatchCommandRecorderInput recorderInput{
        table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
        slotObjects, &sink, nullptr, &attachmentFactory};
    std::optional<std::string_view> recordFailure;
    {
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        if (!recordResult.has_value()) {
            recordFailure = recordResult.error();
        }
    }

    if (recordFailure.has_value()) {
        UNSCOPED_INFO("record error: " << recordFailure.value());
    }
    REQUIRE_FALSE(recordFailure.has_value());
    REQUIRE(sink.m_begin_rendering_count == 1u);
    REQUIRE(sink.m_end_rendering_count == 1u);
    REQUIRE(attachmentFactory.m_create_count == 1u);
    /* The scope's view outlives recording because the submitted commands still reference it. */
    REQUIRE(attachmentFactory.m_destroy_count == 1u);
}

TEST_CASE("Batch recorder records tasks without an instance when the pass has no scope") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    FakeAttachmentFactory attachmentFactory(910u);
    VulkanSlotObjects slotObjects;
    const RenderingResourceSections resources = makeImageResources();

    RenderingEnqueueSections enqueue;
    std::vector<std::byte> commandBytes(48u, std::byte{0});
    writeUint16(commandBytes, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(commandBytes, 4u, 48u);
    writeUint32(commandBytes, 12u, 7u);
    writeUint32(commandBytes, 24u, 2u);
    writeUint32(commandBytes, 32u, 1u);
    writeUint32(commandBytes, 40u, 1u);
    enqueue.m_command_bytes = commandBytes;
    CommandStream stream;
    stream.m_command_blob_relative_offset = 0u;
    stream.m_byte_count = 48u;
    enqueue.m_command_streams.push_back(stream);
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    RenderTask task;
    task.m_task_identifier = 1000u;
    task.m_pass_identifier = 7u;
    task.m_batch_identifier = 200u;
    task.m_command_stream_index = 0u;
    task.m_task_kind = RenderTask::m_kind_graphics;
    enqueue.m_render_tasks.push_back(task);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 1u));

    FrameResourceEntry entry;
    entry.m_resource_handle = imageSlot.m_resource_handle;
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    FrameResourceTable table(1u, {entry});

    const VulkanBatchCommandRecorderInput recorderInput{
        table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
        slotObjects, &sink, nullptr, &attachmentFactory};
    VulkanBatchCommandRecorder recorder(recorderInput);
    const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);

    if (!recordResult.has_value()) {
        UNSCOPED_INFO("record error: " << recordResult.error());
    }
    REQUIRE(recordResult.has_value());
    REQUIRE(sink.m_begin_rendering_count == 0u);
    REQUIRE(sink.m_clear_count == 1u);
}

TEST_CASE("Batch recorder tracks attachment layouts so load-op reuses them") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    FakeAttachmentFactory attachmentFactory(920u);
    VulkanSlotObjects slotObjects;
    const RenderingResourceSections resources = makeImageResources();

    RenderingEnqueueSections enqueue;
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 0u));
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(201u, 8u, 0u));

    FrameResourceEntry entry;
    entry.m_resource_handle = imageSlot.m_resource_handle;
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    FrameResourceTable table(1u, {entry});
    Rendering::Interoperability::RenderingScopeDescription clearScope;
    clearScope.m_pass_identifier = 7u;
    clearScope.m_scope_identifier = 8u;
    clearScope.m_area_width = 16u;
    clearScope.m_area_height = 16u;
    clearScope.m_attachment_window.m_first_index = 0u;
    clearScope.m_attachment_window.m_item_count = 1u;
    Rendering::Interoperability::RenderingScopeDescription loadScope = clearScope;
    loadScope.m_pass_identifier = 8u;
    loadScope.m_scope_identifier = 9u;
    loadScope.m_attachment_window.m_first_index = 1u;
    Rendering::Interoperability::PassAttachmentDescription clearAttachment;
    clearAttachment.m_pass_identifier = 7u;
    clearAttachment.m_scope_identifier = 8u;
    clearAttachment.m_resource_handle = entry.m_resource_handle;
    clearAttachment.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    clearAttachment.m_attachment_slot = 0;
    clearAttachment.m_load_policy = Graph::AttachmentLoadPolicy::CLEAR;
    clearAttachment.m_clear_values = {0.25f, 0.5f, 0.75f, 1.0f};
    Rendering::Interoperability::PassAttachmentDescription loadAttachment = clearAttachment;
    loadAttachment.m_pass_identifier = 8u;
    loadAttachment.m_scope_identifier = 9u;
    loadAttachment.m_load_policy = Graph::AttachmentLoadPolicy::LOAD;
    loadAttachment.m_clear_values = {0.0f, 0.0f, 0.0f, 0.0f};
    table.retainRenderScopes({clearScope, loadScope}, {clearAttachment, loadAttachment});

    const VulkanBatchCommandRecorderInput recorderInput{
        table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
        slotObjects, &sink, nullptr, &attachmentFactory};
    std::optional<std::string_view> recordFailure;
    {
        VulkanBatchCommandRecorder recorder(recorderInput);
        const auto clearResult = recorder.recordBatch(200u, VK_NULL_HANDLE);
        const auto loadResult = recorder.recordBatch(201u, VK_NULL_HANDLE);
        if (!clearResult.has_value()) {
            recordFailure = clearResult.error();
        } else if (!loadResult.has_value()) {
            recordFailure = loadResult.error();
        }
    }

    if (recordFailure.has_value()) {
        UNSCOPED_INFO("record error: " << recordFailure.value());
    }
    REQUIRE_FALSE(recordFailure.has_value());
    REQUIRE(sink.m_begin_rendering_count == 2u);
    /* Only the clear batch transitions (UNDEFINED -> attachment); the load batch already sits in the
       attachment layout, so it must not transition again. */
    REQUIRE(sink.m_transition_count == 1u);
    REQUIRE(sink.m_last_old_layout == VK_IMAGE_LAYOUT_UNDEFINED);
    REQUIRE(sink.m_last_new_layout == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    REQUIRE(attachmentFactory.m_create_count == 2u);
    /* The recorded commands still reference the views, so the recorder keeps them alive until it is
       destroyed: a backend that defers encoding work dereferences them at submit time. */
    REQUIRE(attachmentFactory.m_destroy_count == 2u);
}

TEST_CASE("Batch recorder rejects a load-op attachment without a previous layout") {
    FakeDescriptorBackend descriptorBackend;
    VulkanDescriptorAllocator descriptorAllocator(descriptorBackend);
    FakePipelineBackend pipelineBackend;
    VulkanPipelineAllocator pipelineAllocator(pipelineBackend);
    FakeBackingAccess backingAccess;
    FakeCommandSink sink;
    FakeAttachmentFactory attachmentFactory(930u);
    VulkanSlotObjects slotObjects;
    const RenderingResourceSections resources = makeImageResources();

    RenderingEnqueueSections enqueue;
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u,
                                                             Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue.m_resource_slots.push_back(imageSlot);
    enqueue.m_submission_batches.push_back(makeSubmissionBatch(200u, 7u, 0u));

    FrameResourceEntry entry;
    entry.m_resource_handle = imageSlot.m_resource_handle;
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    FrameResourceTable table(1u, {entry});
    Rendering::Interoperability::RenderingScopeDescription scope;
    scope.m_pass_identifier = 7u;
    scope.m_scope_identifier = 8u;
    scope.m_area_width = 16u;
    scope.m_area_height = 16u;
    scope.m_attachment_window.m_first_index = 0u;
    scope.m_attachment_window.m_item_count = 1u;
    Rendering::Interoperability::PassAttachmentDescription attachment;
    attachment.m_pass_identifier = 7u;
    attachment.m_scope_identifier = 8u;
    attachment.m_resource_handle = entry.m_resource_handle;
    attachment.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    attachment.m_attachment_slot = 0;
    attachment.m_load_policy = Graph::AttachmentLoadPolicy::LOAD;
    table.retainRenderScopes({scope}, {attachment});

    const VulkanBatchCommandRecorderInput recorderInput{
        table, resources, enqueue, backingAccess, descriptorAllocator, pipelineAllocator,
        slotObjects, &sink, nullptr, &attachmentFactory};
    VulkanBatchCommandRecorder recorder(recorderInput);
    const auto recordResult = recorder.recordBatch(200u, VK_NULL_HANDLE);

    REQUIRE_FALSE(recordResult.has_value());
    REQUIRE(recordResult.error()
            == "load-op attachment has no previous layout for this backing");
}
