#include "BarriEww/Vulkan/VkDeviceImageAllocator.hpp"

namespace BarriEww {

VkDeviceImageAllocator::VkDeviceImageAllocator(VkPhysicalDevice physicalDevice,
                                               VkDevice logicalDevice)
    : m_physical_device(physicalDevice), m_logical_device(logicalDevice) {
    vkGetPhysicalDeviceMemoryProperties(m_physical_device, &m_memory_properties);
}

std::expected<VkImage, std::string_view> VkDeviceImageAllocator::createImage(
    const VkImageCreateInfo& createInfo) {
    VkImage image = VK_NULL_HANDLE;
    if (vkCreateImage(m_logical_device, &createInfo, nullptr, &image) != VK_SUCCESS
        || image == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateImage failed");
    }
    return image;
}

VkMemoryRequirements VkDeviceImageAllocator::imageMemoryRequirements(VkImage image) noexcept {
    VkMemoryRequirements requirements{};
    vkGetImageMemoryRequirements(m_logical_device, image, &requirements);
    return requirements;
}

std::expected<std::uint32_t, std::string_view> VkDeviceImageAllocator::selectMemoryType(
    std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) {
    const std::optional<std::uint32_t> memoryTypeIndex =
        selectMemoryTypeIndex(m_memory_properties, typeBits, requiredProperties);
    if (!memoryTypeIndex.has_value()) {
        return std::unexpected("no memory type satisfies the image requirements");
    }
    return memoryTypeIndex.value();
}

std::expected<VkDeviceMemory, std::string_view> VkDeviceImageAllocator::allocateMemory(
    std::uint64_t byteSize, std::uint32_t memoryTypeIndex) {
    VkMemoryAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocateInfo.allocationSize = byteSize;
    allocateInfo.memoryTypeIndex = memoryTypeIndex;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    if (vkAllocateMemory(m_logical_device, &allocateInfo, nullptr, &memory) != VK_SUCCESS
        || memory == VK_NULL_HANDLE) {
        return std::unexpected("vkAllocateMemory failed");
    }
    return memory;
}

std::expected<void, std::string_view> VkDeviceImageAllocator::bindImageMemory(
    VkImage image, VkDeviceMemory memory, std::uint64_t memoryOffset) {
    if (vkBindImageMemory(m_logical_device, image, memory, memoryOffset) != VK_SUCCESS) {
        return std::unexpected("vkBindImageMemory failed");
    }
    return std::expected<void, std::string_view>{};
}

void VkDeviceImageAllocator::destroyImage(VkImage image) noexcept {
    if (image != VK_NULL_HANDLE) {
        vkDestroyImage(m_logical_device, image, nullptr);
    }
}

void VkDeviceImageAllocator::freeMemory(VkDeviceMemory memory) noexcept {
    if (memory != VK_NULL_HANDLE) {
        vkFreeMemory(m_logical_device, memory, nullptr);
    }
}

} // namespace BarriEww
