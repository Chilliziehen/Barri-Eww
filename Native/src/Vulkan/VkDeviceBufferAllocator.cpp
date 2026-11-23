#include "BarriEww/Vulkan/VkDeviceBufferAllocator.hpp"

namespace BarriEww {

VkDeviceBufferAllocator::VkDeviceBufferAllocator(VkPhysicalDevice physicalDevice,
                                                 VkDevice logicalDevice,
                                                 std::uint32_t graphicsQueueFamily)
    : m_physical_device(physicalDevice),
      m_logical_device(logicalDevice),
      m_graphics_queue_family(graphicsQueueFamily) {
    vkGetPhysicalDeviceMemoryProperties(m_physical_device, &m_memory_properties);
}

std::expected<VkBuffer, std::string_view> VkDeviceBufferAllocator::createBuffer(
    const VkBufferCreateInfo& createInfo) {
    VkBuffer buffer = VK_NULL_HANDLE;
    if (vkCreateBuffer(m_logical_device, &createInfo, nullptr, &buffer) != VK_SUCCESS
        || buffer == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateBuffer failed");
    }
    return buffer;
}

VkMemoryRequirements VkDeviceBufferAllocator::bufferMemoryRequirements(
    VkBuffer buffer) noexcept {
    VkMemoryRequirements requirements{};
    vkGetBufferMemoryRequirements(m_logical_device, buffer, &requirements);
    return requirements;
}

std::expected<std::uint32_t, std::string_view> VkDeviceBufferAllocator::selectMemoryType(
    std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) {
    const std::optional<std::uint32_t> memoryTypeIndex =
        selectMemoryTypeIndex(m_memory_properties, typeBits, requiredProperties);
    if (!memoryTypeIndex.has_value()) {
        return std::unexpected("no memory type satisfies the buffer requirements");
    }
    return memoryTypeIndex.value();
}

std::expected<VkDeviceMemory, std::string_view> VkDeviceBufferAllocator::allocateMemory(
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

std::expected<void, std::string_view> VkDeviceBufferAllocator::bindBufferMemory(
    VkBuffer buffer, VkDeviceMemory memory, std::uint64_t memoryOffset) {
    if (vkBindBufferMemory(m_logical_device, buffer, memory, memoryOffset) != VK_SUCCESS) {
        return std::unexpected("vkBindBufferMemory failed");
    }
    return std::expected<void, std::string_view>{};
}

void VkDeviceBufferAllocator::destroyBuffer(VkBuffer buffer) noexcept {
    if (buffer != VK_NULL_HANDLE) {
        vkDestroyBuffer(m_logical_device, buffer, nullptr);
    }
}

void VkDeviceBufferAllocator::freeMemory(VkDeviceMemory memory) noexcept {
    if (memory != VK_NULL_HANDLE) {
        vkFreeMemory(m_logical_device, memory, nullptr);
    }
}

} // namespace BarriEww
