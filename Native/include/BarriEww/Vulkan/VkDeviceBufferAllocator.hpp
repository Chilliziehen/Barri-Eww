#pragma once

#include "BarriEww/Vulkan/VulkanBufferAllocator.hpp"
#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the runtime owner thread.
 * Production allocator: creates real VkBuffer objects, asks the device for requirements, selects a
 * memory type from the physical-device properties and binds the allocation. It never guesses a
 * memory type and never keeps handles after the runtime is destroyed.
 */
class VkDeviceBufferAllocator final : public VulkanBufferAllocator {
public:
    /**
     * @param VkPhysicalDevice physicalDevice Borrowed physical device
     * @param VkDevice logicalDevice Borrowed logical device
     * @param std::uint32_t graphicsQueueFamily Queue family that owns the buffers
     */
    VkDeviceBufferAllocator(VkPhysicalDevice physicalDevice, VkDevice logicalDevice,
                            std::uint32_t graphicsQueueFamily);

    [[nodiscard]] std::expected<VkBuffer, std::string_view> createBuffer(
        const VkBufferCreateInfo& createInfo) override;

    [[nodiscard]] VkMemoryRequirements bufferMemoryRequirements(VkBuffer buffer) noexcept override;

    [[nodiscard]] std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override;

    [[nodiscard]] std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override;

    [[nodiscard]] std::expected<void, std::string_view> bindBufferMemory(
        VkBuffer buffer, VkDeviceMemory memory, std::uint64_t memoryOffset) override;

    void destroyBuffer(VkBuffer buffer) noexcept override;

    void freeMemory(VkDeviceMemory memory) noexcept override;

private:
    VkPhysicalDevice m_physical_device;
    VkDevice m_logical_device;
    std::uint32_t m_graphics_queue_family;
    VkPhysicalDeviceMemoryProperties m_memory_properties{};
};

} // namespace BarriEww
