#pragma once

#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"
#include "BarriEww/Vulkan/VulkanImageAllocator.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the runtime owner thread.
 * Production image allocator: creates the VkImage, asks the device for requirements, selects a
 * memory type from the physical-device properties and binds a device-local allocation.
 */
class VkDeviceImageAllocator final : public VulkanImageAllocator {
public:
    VkDeviceImageAllocator(VkPhysicalDevice physicalDevice, VkDevice logicalDevice);

    [[nodiscard]] std::expected<VkImage, std::string_view> createImage(
        const VkImageCreateInfo& createInfo) override;

    [[nodiscard]] VkMemoryRequirements imageMemoryRequirements(VkImage image) noexcept override;

    [[nodiscard]] std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) override;

    [[nodiscard]] std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) override;

    [[nodiscard]] std::expected<void, std::string_view> bindImageMemory(
        VkImage image, VkDeviceMemory memory, std::uint64_t memoryOffset) override;

    void destroyImage(VkImage image) noexcept override;

    void freeMemory(VkDeviceMemory memory) noexcept override;

private:
    VkPhysicalDevice m_physical_device;
    VkDevice m_logical_device;
    VkPhysicalDeviceMemoryProperties m_memory_properties{};
};

} // namespace BarriEww
