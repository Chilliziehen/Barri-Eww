#include "BarriEww/Vulkan/VulkanExecutionBackendFactory.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingCommandLayout.hpp"
#include "BarriEww/Rendering/Interoperability/RenderingCommandStream.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <memory>
#include <optional>
#include <span>
#include <string_view>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeCommandBackend final : public VulkanCommandBackend {
    [[nodiscard]] VkDevice logicalDevice() const noexcept override {
        return VK_NULL_HANDLE;
    }

public:
    std::expected<VkCommandPool, std::string_view> createPool(std::uint32_t queueFamilyIndex,
                                                              VkCommandPoolCreateFlags flags) override {
        (void) flags;
        (void) queueFamilyIndex;
        return reinterpret_cast<VkCommandPool>(static_cast<std::uintptr_t>(1u));
    }

    std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) override {
        (void) pool;
        (void) level;
        return reinterpret_cast<VkCommandBuffer>(static_cast<std::uintptr_t>(2u));
    }

    std::expected<void, std::string_view> beginBuffer(VkCommandBuffer buffer,
                                                      VkCommandBufferUsageFlags usage) override {
        (void) buffer;
        (void) usage;
        return {};
    }

    std::expected<void, std::string_view> endBuffer(VkCommandBuffer buffer) override {
        (void) buffer;
        return {};
    }

    std::expected<VkFence, std::string_view> createFence() override {
        return reinterpret_cast<VkFence>(static_cast<std::uintptr_t>(3u));
    }

    std::expected<void, std::string_view> submit(VkCommandBuffer buffer, VkQueue queue,
                                                 VkFence fence) override {
        (void) buffer;
        (void) queue;
        (void) fence;
        ++m_submit_count;
        return {};
    }

    std::expected<void, std::string_view> waitFence(VkFence fence,
                                                    std::uint64_t timeoutNanoseconds) override {
        (void) fence;
        (void) timeoutNanoseconds;
        return {};
    }

    std::expected<bool, std::string_view> getFenceStatus(VkFence fence) override {
        (void) fence;
        return false;
    }

    void destroyFence(VkFence fence) noexcept override {
        (void) fence;
    }

    void freeBuffer(VkCommandPool pool, VkCommandBuffer buffer) noexcept override {
        (void) pool;
        (void) buffer;
    }

    void destroyPool(VkCommandPool pool) noexcept override {
        (void) pool;
    }

    std::uint32_t m_submit_count = 0u;
};

class FakeDescriptorBackend final : public VulkanDescriptorBackend {
public:
    std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override {
        (void) createInfo;
        return reinterpret_cast<VkDescriptorSetLayout>(static_cast<std::uintptr_t>(4u));
    }

    std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override {
        (void) createInfo;
        return reinterpret_cast<VkDescriptorPool>(static_cast<std::uintptr_t>(5u));
    }

    std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override {
        (void) pool;
        (void) setLayout;
        return reinterpret_cast<VkDescriptorSet>(static_cast<std::uintptr_t>(6u));
    }

    void destroyPool(VkDescriptorPool pool) noexcept override {
        (void) pool;
    }

    void updateDescriptorSets(std::span<const VkWriteDescriptorSet> writes) override {
        m_write_count += static_cast<std::uint32_t>(writes.size());
    }

    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override {
        (void) setLayout;
    }

    std::uint32_t m_write_count = 0u;
};

/** Fake sampler backend: hands out a non-null handle so texture materialization can proceed. */
class FakeSamplerBackend final : public VulkanSamplerBackend {
public:
    std::expected<VkSampler, std::string_view> createSampler(
        const VkSamplerCreateInfo&) override {
        ++m_create_count;
        return reinterpret_cast<VkSampler>(static_cast<std::uintptr_t>(40u));
    }

    void destroySampler(VkSampler) noexcept override {
        ++m_destroy_count;
    }

    std::uint32_t m_create_count = 0u;
    std::uint32_t m_destroy_count = 0u;
};

class FakePipelineBackend final : public VulkanPipelineBackend {
public:
    std::expected<VkPipelineLayout, std::string_view> createPipelineLayout(
        const VkPipelineLayoutCreateInfo& createInfo) override {
        (void) createInfo;
        return reinterpret_cast<VkPipelineLayout>(static_cast<std::uintptr_t>(7u));
    }

    std::expected<VkShaderModule, std::string_view> createShaderModule(
        const VkShaderModuleCreateInfo& createInfo) override {
        (void) createInfo;
        ++m_module_count;
        return reinterpret_cast<VkShaderModule>(static_cast<std::uintptr_t>(8u + m_module_count));
    }

    std::expected<VkPipeline, std::string_view> createGraphicsPipeline(
        const VkGraphicsPipelineCreateInfo& createInfo) override {
        (void) createInfo;
        ++m_pipeline_count;
        return reinterpret_cast<VkPipeline>(static_cast<std::uintptr_t>(9u));
    }

    void destroyPipeline(VkPipeline pipeline) noexcept override { (void) pipeline; }
    void destroyPipelineLayout(VkPipelineLayout pipelineLayout) noexcept override {
        (void) pipelineLayout;
    }
    void destroyShaderModule(VkShaderModule shaderModule) noexcept override {
        (void) shaderModule;
    }

    std::uint32_t m_module_count = 0u;
    std::uint32_t m_pipeline_count = 0u;
};

class FakeBackingAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(std::uint64_t backingIdentifier) const noexcept override {
        (void) backingIdentifier;
        return std::nullopt;
    }

    std::optional<VulkanImageHandles> getImage(std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != 2u) {
            return std::nullopt;
        }
        VulkanImageHandles handles;
        handles.m_image = reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(11u));
        return handles;
    }
};

class FakeSink final : public RenderingCommandSink {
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
    VkImageLayout m_last_old_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    VkImageLayout m_last_new_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    std::uint32_t m_end_rendering_count = 0u;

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
    }

    void cmdPushConstants(VkPipelineLayout, VkShaderStageFlags, std::uint32_t,
                          std::span<const std::byte>) noexcept override {
    }

    void cmdBindDescriptorSets(VkPipelineBindPoint, VkPipelineLayout, VkDescriptorSet,
                               std::uint32_t, std::span<const std::uint32_t>) noexcept override {
    }

    std::uint32_t m_clear_count = 0u;
};

class FakeSinkFactory final : public RenderingCommandSinkFactory {
public:
    std::unique_ptr<RenderingCommandSink> create(VkCommandBuffer commandBuffer) override {
        (void) commandBuffer;
        ++m_create_count;
        m_sink = std::make_unique<FakeSink>();
        return std::unique_ptr<RenderingCommandSink>(new FakeSink());
    }

    std::uint32_t m_create_count = 0u;
    std::unique_ptr<FakeSink> m_sink;
};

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

std::shared_ptr<const RenderingEnqueueSections> makeEnqueueSections() {
    auto enqueue = std::make_shared<RenderingEnqueueSections>();
    SlotSelection bindingSlot;
    bindingSlot.m_selection_identifier = 400u;
    bindingSlot.m_plan_identifier = 9u;
    enqueue->m_binding_slots.push_back(bindingSlot);
    SlotSelection pipelineSlot;
    pipelineSlot.m_selection_identifier = 500u;
    pipelineSlot.m_plan_identifier = 31u;
    enqueue->m_pipeline_slots.push_back(pipelineSlot);
    ResourceSlot imageSlot;
    imageSlot.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u, Foundation::ResourceKind::IMAGE};
    imageSlot.m_resource_range = Foundation::ResourceRange{
        Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 2u, 0u, 1u, 0u, 1u, 0u, 0u};
    imageSlot.m_view_format = 5u;
    imageSlot.m_view_kind = 3u;
    imageSlot.m_table_entry_identifier = 1u;
    enqueue->m_resource_slots.push_back(imageSlot);
    static std::vector<std::byte> commandBytes;
    commandBytes.assign(48u, std::byte{0});
    writeUint16(commandBytes, 0u, RenderingCommandLayout::m_opcode_clear_depth_stencil_image);
    writeUint32(commandBytes, 4u, 48u);
    writeUint32(commandBytes, 8u, 0u);
    writeUint32(commandBytes, 12u, 7u);
    writeUint32(commandBytes, 16u, 0x3F800000u);
    writeUint32(commandBytes, 24u, 2u);
    writeUint32(commandBytes, 32u, 1u);
    writeUint32(commandBytes, 40u, 1u);
    enqueue->m_command_bytes =
        std::span<const std::byte>(commandBytes.data(), commandBytes.size());
    CommandStream stream;
    stream.m_command_blob_relative_offset = 0u;
    stream.m_byte_count = 48u;
    enqueue->m_command_streams.push_back(stream);
    RenderTask task;
    task.m_task_identifier = 1000u;
    task.m_pass_identifier = 7u;
    task.m_batch_identifier = 200u;
    task.m_command_stream_index = 0u;
    task.m_task_kind = RenderTask::m_kind_graphics;
    enqueue->m_render_tasks.push_back(task);
    return enqueue;
}

std::shared_ptr<const FrameResourceTable> makeFrameTable() {
    FrameResourceEntry entry;
    entry.m_resource_handle = Foundation::ResourceHandle{5u, 3u, 9u, Foundation::ResourceKind::IMAGE};
    entry.m_backing_identifier = 2u;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    auto table = std::make_shared<FrameResourceTable>(1u, std::vector<FrameResourceEntry>{entry});
    auto materials = std::make_shared<RenderingMaterialSections>();
    BindingLayout bindingLayout;
    bindingLayout.m_layout_identifier = 9u;
    bindingLayout.m_binding_window = PlanWindow{0u, 1u};
    materials->m_binding_layouts.push_back(bindingLayout);
    LayoutBinding layoutBinding;
    layoutBinding.m_binding_number = 7u;
    layoutBinding.m_descriptor_kind = Bindings::DescriptorKind::COMBINED_IMAGE_SAMPLER;
    layoutBinding.m_descriptor_count = 1u;
    layoutBinding.m_stage_mask = Bindings::m_stage_fragment;
    materials->m_layout_bindings.push_back(layoutBinding);
    Pipeline pipeline;
    pipeline.m_pipeline_identifier = 31u;
    pipeline.m_layout_index = 0u;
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
    materials->m_pipelines.push_back(pipeline);
    ShaderBlob vertexBlob;
    vertexBlob.m_blob_relative_offset = 0u;
    vertexBlob.m_byte_count = 20u;
    vertexBlob.m_content_version = 1u;
    vertexBlob.m_stage_mask = Bindings::m_stage_vertex;
    materials->m_shader_blobs.push_back(vertexBlob);
    ShaderBlob fragmentBlob = vertexBlob;
    fragmentBlob.m_blob_relative_offset = 20u;
    fragmentBlob.m_stage_mask = Bindings::m_stage_fragment;
    materials->m_shader_blobs.push_back(fragmentBlob);
    std::vector<std::byte> dataBytes(40u, std::byte{0});
    writeUint32(dataBytes, 0u, 0x07230203u);
    writeUint32(dataBytes, 20u, 0x07230203u);
    table->retainMaterialSections(materials, std::move(dataBytes));
    return table;
}

} // namespace

TEST_CASE("Execution backend factory assembles a recording bundle") {
    FakeCommandBackend commandBackend;
    FakeDescriptorBackend descriptorBackend;
    FakeSamplerBackend samplerBackend;
    FakePipelineBackend pipelineBackend;
    FakeBackingAccess backingAccess;
    FakeSinkFactory sinkFactory;
    VulkanExecutionBackendFactory factory(commandBackend, backingAccess, descriptorBackend,
                                          samplerBackend, pipelineBackend, VK_NULL_HANDLE, 0u, 7u);
    factory.setSinkFactory(&sinkFactory);
    ExecutionBackendCreateRequest request;
    request.m_batch_identifiers = {200u};
    request.m_frame_table = makeFrameTable();
    request.m_enqueue = makeEnqueueSections();
    {
        /* The recorder resolves the batch's pass to decide whether a rendering instance is opened. */
        auto enqueueWithBatch = std::make_shared<RenderingEnqueueSections>(
            *request.m_enqueue);
        Rendering::Interoperability::SubmissionBatch batch;
        batch.m_batch_identifier = 200u;
        batch.m_pass_identifier = 7u;
        batch.m_task_window.m_first_index = 0u;
        batch.m_task_window.m_item_count = 1u;
        enqueueWithBatch->m_submission_batches.push_back(batch);
        request.m_enqueue = enqueueWithBatch;
    }

    auto backend = factory.create(request);
    REQUIRE(backend.has_value());
    REQUIRE(backend.value() != nullptr);

    REQUIRE(backend.value()->record().has_value());
    REQUIRE(sinkFactory.m_create_count == 1u);
    REQUIRE(pipelineBackend.m_pipeline_count == 1u);
    REQUIRE(pipelineBackend.m_module_count == 2u);

    const auto token = backend.value()->submit(200u, 1u);
    REQUIRE(token.has_value());
    REQUIRE(token->m_submission_sequence == 1u);
    REQUIRE_FALSE(backend.value()->isComplete(token.value()));
    backend.value().reset();
}

TEST_CASE("Execution backend factory refuses requests without a frame table") {
    FakeCommandBackend commandBackend;
    FakeDescriptorBackend descriptorBackend;
    FakeSamplerBackend samplerBackend;
    FakePipelineBackend pipelineBackend;
    FakeBackingAccess backingAccess;
    VulkanExecutionBackendFactory factory(commandBackend, backingAccess, descriptorBackend,
                                          samplerBackend, pipelineBackend, VK_NULL_HANDLE, 0u, 7u);
    ExecutionBackendCreateRequest request;
    request.m_batch_identifiers = {200u};
    request.m_enqueue = makeEnqueueSections();
    {
        /* The recorder resolves the batch's pass to decide whether a rendering instance is opened. */
        auto enqueueWithBatch = std::make_shared<RenderingEnqueueSections>(
            *request.m_enqueue);
        Rendering::Interoperability::SubmissionBatch batch;
        batch.m_batch_identifier = 200u;
        batch.m_pass_identifier = 7u;
        batch.m_task_window.m_first_index = 0u;
        batch.m_task_window.m_item_count = 1u;
        enqueueWithBatch->m_submission_batches.push_back(batch);
        request.m_enqueue = enqueueWithBatch;
    }
    REQUIRE_FALSE(factory.create(request).has_value());

    ExecutionBackendCreateRequest withoutEnqueue;
    withoutEnqueue.m_frame_table = makeFrameTable();
    REQUIRE_FALSE(factory.create(withoutEnqueue).has_value());
}
