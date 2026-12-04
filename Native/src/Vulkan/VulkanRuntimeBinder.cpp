#include "BarriEww/Vulkan/VulkanRuntimeBinder.hpp"

#include "BarriEww/Vulkan/VulkanUploadExecutor.hpp"

namespace BarriEww {

VulkanRuntimeBinder::VulkanRuntimeBinder(VulkanBufferAllocator& bufferAllocator,
                                         VulkanImageAllocator& imageAllocator,
                                         VulkanCommandBackend& commandBackend,
                                         VulkanUploadBackend& uploadBackend,
                                         VulkanDescriptorBackend& descriptorBackend,
                                         VulkanSamplerBackend& samplerBackend,
                                         VulkanPipelineBackend& pipelineBackend, VkQueue queue,
                                         std::uint32_t queueFamilyIndex,
                                         std::uint64_t deviceGeneration,
                                         VkDevice logicalDevice)
    : m_buffer_allocator(bufferAllocator),
      m_image_allocator(imageAllocator),
      m_command_backend(commandBackend),
      m_upload_backend(uploadBackend),
      m_descriptor_backend(descriptorBackend),
      m_sampler_backend(samplerBackend),
      m_pipeline_backend(pipelineBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex),
      m_device_generation(deviceGeneration),
      m_logical_device(logicalDevice),
      m_resource_driver(std::make_unique<VulkanResourceDriver>(m_buffer_allocator,
                                                               m_image_allocator)),
      m_resource_manager(std::make_unique<Rendering::Interoperability::VulkanResourceManager>(
          *m_resource_driver)),
      m_upload_executor(std::make_unique<VulkanUploadExecutor>(
          m_command_backend, m_upload_backend, *m_resource_driver, m_queue_family_index,
          m_queue)),
      m_image_state_cache(std::make_unique<VulkanImageStateCache>()),
      m_execution_backend_factory(std::make_unique<VulkanExecutionBackendFactory>(
          m_command_backend, *m_resource_driver, m_descriptor_backend, m_sampler_backend,
          m_pipeline_backend, m_queue, m_queue_family_index, m_device_generation,
          m_image_state_cache.get())),
      m_frame_output_reader(m_logical_device == VK_NULL_HANDLE
                                ? nullptr
                                : std::make_unique<VulkanFrameOutputReader>(
                                      m_logical_device, *m_resource_driver, m_command_backend,
                                      m_upload_backend, m_queue, m_queue_family_index)) {
}

VulkanRuntimeBinder::~VulkanRuntimeBinder() = default;

bool VulkanRuntimeBinder::bind(Rendering::Interoperability::RenderingRuntime& runtime) {
    runtime.attachResourceManager(std::move(m_resource_manager));
    if (runtime.getResourceManager() == nullptr) {
        return false;
    }
    runtime.attachUploadExecutor(std::move(m_upload_executor));
    if (runtime.getUploadExecutor() == nullptr) {
        return false;
    }
    runtime.attachExecutionBackendFactory(std::move(m_execution_backend_factory));
    if (runtime.getExecutionBackendFactory() == nullptr) {
        return false;
    }
    if (m_frame_output_reader != nullptr) {
        runtime.attachFrameOutputReader(std::move(m_frame_output_reader));
        return runtime.getFrameOutputReader() != nullptr;
    }
    return true;
}

VulkanResourceDriver& VulkanRuntimeBinder::getResourceDriver() noexcept {
    return *m_resource_driver;
}

VulkanImageStateCache& VulkanRuntimeBinder::getImageStateCache() noexcept {
    return *m_image_state_cache;
}

} // namespace BarriEww
