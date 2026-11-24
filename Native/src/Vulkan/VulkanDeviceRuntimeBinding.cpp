#include "BarriEww/Vulkan/VulkanDeviceRuntimeBinding.hpp"

namespace BarriEww {

std::expected<std::unique_ptr<VulkanDeviceRuntimeBinding>, std::string_view>
VulkanDeviceRuntimeBinding::create(VkPhysicalDevice physicalDevice, VkDevice logicalDevice,
                                   VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily,
                                   std::uint64_t deviceGeneration) {
    if (physicalDevice == VK_NULL_HANDLE) {
        return std::unexpected("physical device handle is required");
    }
    if (logicalDevice == VK_NULL_HANDLE) {
        return std::unexpected("logical device handle is required");
    }
    if (graphicsQueue == VK_NULL_HANDLE) {
        return std::unexpected("graphics queue handle is required");
    }
    if (deviceGeneration == 0u) {
        return std::unexpected("device generation must be positive");
    }
    return std::unique_ptr<VulkanDeviceRuntimeBinding>(new VulkanDeviceRuntimeBinding(
        physicalDevice, logicalDevice, graphicsQueue, graphicsQueueFamily, deviceGeneration));
}

VulkanDeviceRuntimeBinding::VulkanDeviceRuntimeBinding(VkPhysicalDevice physicalDevice,
                                                       VkDevice logicalDevice,
                                                       VkQueue graphicsQueue,
                                                       std::uint32_t graphicsQueueFamily,
                                                       std::uint64_t deviceGeneration)
    : m_buffer_allocator(physicalDevice, logicalDevice, graphicsQueueFamily),
      m_image_allocator(physicalDevice, logicalDevice),
      m_command_backend(logicalDevice, graphicsQueue),
      m_upload_backend(physicalDevice, logicalDevice),
      m_descriptor_backend(logicalDevice),
      m_pipeline_backend(logicalDevice),
      m_binder(m_buffer_allocator, m_image_allocator, m_command_backend, m_upload_backend,
               m_descriptor_backend, m_pipeline_backend, graphicsQueue, graphicsQueueFamily,
               deviceGeneration, logicalDevice) {
}

VulkanDeviceRuntimeBinding::~VulkanDeviceRuntimeBinding() = default;

bool VulkanDeviceRuntimeBinding::attachTo(
    Rendering::Interoperability::RenderingRuntime& runtime) {
    return m_binder.bind(runtime);
}

VulkanRuntimeBinder& VulkanDeviceRuntimeBinding::getBinder() noexcept {
    return m_binder;
}

bool VulkanDeviceRuntimeBinding::attachWithContext(
    Rendering::Interoperability::RenderingRuntime& runtime, void* context) {
    if (context == nullptr) {
        return false;
    }
    return static_cast<VulkanDeviceRuntimeBinding*>(context)->attachTo(runtime);
}

} // namespace BarriEww
