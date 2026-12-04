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
      m_sampler_backend(logicalDevice),
      m_pipeline_backend(logicalDevice),
      m_binder(m_buffer_allocator, m_image_allocator, m_command_backend, m_upload_backend,
               m_descriptor_backend, m_sampler_backend, m_pipeline_backend, graphicsQueue,
               graphicsQueueFamily, deviceGeneration, logicalDevice) {
}

VulkanDeviceRuntimeBinding::~VulkanDeviceRuntimeBinding() = default;

bool VulkanDeviceRuntimeBinding::attachTo(
    Rendering::Interoperability::RenderingRuntime& runtime) {
    return m_binder.bind(runtime);
}

VulkanRuntimeBinder& VulkanDeviceRuntimeBinding::getBinder() noexcept {
    return m_binder;
}

std::expected<std::uint64_t, std::string_view> VulkanDeviceRuntimeBinding::importExternalImage(
    std::uintptr_t imageHandle, std::uint32_t aspectMask, std::uint32_t initialLayout) {
    const auto backing = m_binder.getResourceDriver().importExternalImage(
        reinterpret_cast<VkImage>(imageHandle));
    if (!backing.has_value()) {
        return std::unexpected(backing.error());
    }
    /* The host states the layout it left the image in; recording it lets a LOAD pass transition
       from something real instead of guessing. */
    m_binder.getImageStateCache().record(backing->m_backing_identifier, aspectMask,
                                         static_cast<VkImageLayout>(initialLayout));
    return backing->m_backing_identifier;
}

std::expected<std::uint64_t, std::string_view> VulkanDeviceRuntimeBinding::importExternalBuffer(
    std::uintptr_t bufferHandle, std::uint64_t byteSize) {
    const auto backing = m_binder.getResourceDriver().importExternalBuffer(
        reinterpret_cast<VkBuffer>(bufferHandle), byteSize);
    if (!backing.has_value()) {
        return std::unexpected(backing.error());
    }
    return backing->m_backing_identifier;
}

bool VulkanDeviceRuntimeBinding::attachWithContext(
    Rendering::Interoperability::RenderingRuntime& runtime, void* context) {
    if (context == nullptr) {
        return false;
    }
    return static_cast<VulkanDeviceRuntimeBinding*>(context)->attachTo(runtime);
}

} // namespace BarriEww
