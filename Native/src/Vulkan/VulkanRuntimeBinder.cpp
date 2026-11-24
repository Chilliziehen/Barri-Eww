#include "BarriEww/Vulkan/VulkanRuntimeBinder.hpp"

#include "BarriEww/Vulkan/VulkanUploadExecutor.hpp"

namespace BarriEww {

VulkanRuntimeBinder::VulkanRuntimeBinder(VulkanBufferAllocator& bufferAllocator,
                                         VulkanImageAllocator& imageAllocator,
                                         VulkanCommandBackend& commandBackend,
                                         VulkanUploadBackend& uploadBackend,
                                         VulkanDescriptorBackend& descriptorBackend,
                                         VulkanPipelineBackend& pipelineBackend, VkQueue queue,
                                         std::uint32_t queueFamilyIndex,
                                         std::uint64_t deviceGeneration)
    : m_buffer_allocator(bufferAllocator),
      m_image_allocator(imageAllocator),
      m_command_backend(commandBackend),
      m_upload_backend(uploadBackend),
      m_descriptor_backend(descriptorBackend),
      m_pipeline_backend(pipelineBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex),
      m_device_generation(deviceGeneration),
      m_resource_driver(std::make_unique<VulkanResourceDriver>(m_buffer_allocator,
                                                               m_image_allocator)),
      m_resource_manager(std::make_unique<Rendering::Interoperability::VulkanResourceManager>(
          *m_resource_driver)),
      m_upload_executor(std::make_unique<VulkanUploadExecutor>(
          m_command_backend, m_upload_backend, *m_resource_driver, m_queue_family_index,
          m_queue)),
      m_execution_backend_factory(std::make_unique<VulkanExecutionBackendFactory>(
          m_command_backend, *m_resource_driver, m_descriptor_backend, m_pipeline_backend,
          m_queue, m_queue_family_index, m_device_generation)) {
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
    return runtime.getExecutionBackendFactory() != nullptr;
}

VulkanResourceDriver& VulkanRuntimeBinder::getResourceDriver() noexcept {
    return *m_resource_driver;
}

} // namespace BarriEww
