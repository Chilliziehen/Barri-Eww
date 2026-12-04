#include "BarriEww/Vulkan/VulkanExecutionBackendFactory.hpp"

#include "BarriEww/Vulkan/VkDeviceCommandSink.hpp"

namespace BarriEww {
namespace {

/**
 * @note ThreadSafety: Owned by one ticket; every call runs on the owner thread.
 * Per-execution bundle. Member declaration order is the construction order and destruction runs in
 * reverse, so:
 *   1-2  frame table and the deep-copied enqueue sections outlive every consumer;
 *   3-5  allocators and slot objects outlive the recorder that releases through them;
 *   6    recorder input only borrows 1-5 and the factory-owned sink factory;
 *   7    recorder is destroyed before 3-5, releasing its descriptor sets, samplers and pipelines;
 *   8    execution backend is destroyed first (frees command buffers/fences) and only borrows the
 *        recorder through a no-op deleter, which is safe because it dies before the recorder.
 */
class VulkanExecutionBundle final
    : public Rendering::Interoperability::ExecutionBackend {
public:
    VulkanExecutionBundle(VulkanCommandBackend& commandBackend,
                          const VulkanBackingAccess& backingAccess,
                          VulkanDescriptorBackend& descriptorBackend,
                          VulkanSamplerBackend& samplerBackend,
                          VulkanPipelineBackend& pipelineBackend, VkQueue queue,
                          std::uint32_t queueFamilyIndex, std::uint64_t deviceGeneration,
                          const Rendering::Interoperability::ExecutionBackendCreateRequest&
                              request,
                          RenderingCommandSinkFactory& sinkFactory,
                          RenderingScopeAttachmentFactory* attachmentFactory,
                          VulkanImageStateCache* stateCache)
        : m_frame_table(request.m_frame_table),
          m_enqueue_sections(request.m_enqueue),
          m_descriptor_allocator(descriptorBackend),
          m_sampler_allocator(samplerBackend),
          m_pipeline_allocator(pipelineBackend),
          m_recorder_input{*m_frame_table, /*resources=*/m_empty_resources,
                           *m_enqueue_sections, backingAccess, m_descriptor_allocator,
                           m_pipeline_allocator, m_slot_objects, /*sink=*/nullptr,
                           &sinkFactory, attachmentFactory, stateCache, &m_sampler_allocator},
          m_recorder(m_recorder_input),
          m_execution_backend(commandBackend, queue, queueFamilyIndex, deviceGeneration,
                              request.m_batch_identifiers) {
        m_execution_backend.attachBorrowedCommandRecorder(&m_recorder);
    }

    std::expected<void, std::string_view> record() override {
        return m_execution_backend.record();
    }

    std::expected<Rendering::Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) override {
        return m_execution_backend.submit(batchIdentifier, receiptSequence);
    }

    bool isComplete(
        const Rendering::Foundation::CompletionToken& completionToken) const override {
        return m_execution_backend.isComplete(completionToken);
    }

    /* The ticket only sees this bundle, so the observation seam has to pass through it. */
    [[nodiscard]] std::size_t getMaterializedPipelineCount() const noexcept override {
        return m_execution_backend.getMaterializedPipelineCount();
    }

    [[nodiscard]] std::size_t getMaterializedBindingCount() const noexcept override {
        return m_execution_backend.getMaterializedBindingCount();
    }

private:
    Rendering::Interoperability::RenderingResourceSections m_empty_resources;
    std::shared_ptr<const Rendering::Interoperability::FrameResourceTable> m_frame_table;
    std::shared_ptr<const Rendering::Interoperability::RenderingEnqueueSections>
        m_enqueue_sections;
    VulkanDescriptorAllocator m_descriptor_allocator;
    VulkanSamplerAllocator m_sampler_allocator;
    VulkanPipelineAllocator m_pipeline_allocator;
    VulkanSlotObjects m_slot_objects;
    VulkanBatchCommandRecorderInput m_recorder_input;
    VulkanBatchCommandRecorder m_recorder;
    VulkanExecutionBackend m_execution_backend;
};

} // namespace

VulkanExecutionBackendFactory::VulkanExecutionBackendFactory(
    VulkanCommandBackend& commandBackend, const VulkanBackingAccess& backingAccess,
    VulkanDescriptorBackend& descriptorBackend, VulkanSamplerBackend& samplerBackend,
    VulkanPipelineBackend& pipelineBackend, VkQueue queue, std::uint32_t queueFamilyIndex,
    std::uint64_t deviceGeneration, VulkanImageStateCache* stateCache)
    : m_command_backend(commandBackend),
      m_backing_access(backingAccess),
      m_descriptor_backend(descriptorBackend),
      m_sampler_backend(samplerBackend),
      m_pipeline_backend(pipelineBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex),
      m_device_generation(deviceGeneration),
      m_state_cache(stateCache),
      m_attachment_factory(commandBackend.logicalDevice() == VK_NULL_HANDLE
                               ? nullptr
                               : std::make_unique<VkDeviceScopeAttachmentFactory>(
                                     commandBackend.logicalDevice())) {
}

std::expected<std::unique_ptr<Rendering::Interoperability::ExecutionBackend>, std::string_view>
VulkanExecutionBackendFactory::create(
    const Rendering::Interoperability::ExecutionBackendCreateRequest& request) {
    if (request.m_frame_table == nullptr) {
        return std::unexpected("enqueue needs a live frame table");
    }
    if (request.m_enqueue == nullptr) {
        return std::unexpected("enqueue needs its decoded sections");
    }
    return std::unique_ptr<Rendering::Interoperability::ExecutionBackend>(
        std::make_unique<VulkanExecutionBundle>(
            m_command_backend, m_backing_access, m_descriptor_backend, m_sampler_backend,
            m_pipeline_backend, m_queue, m_queue_family_index, m_device_generation, request,
            m_sink_factory != nullptr ? *m_sink_factory : *this,
            m_attachment_factory.get(), m_state_cache));
}

std::unique_ptr<RenderingCommandSink> VulkanExecutionBackendFactory::create(
    VkCommandBuffer commandBuffer) {
    return std::make_unique<VkDeviceCommandSink>(commandBuffer);
}

void VulkanExecutionBackendFactory::setSinkFactory(
    RenderingCommandSinkFactory* sinkFactory) noexcept {
    m_sink_factory = sinkFactory;
}

} // namespace BarriEww
