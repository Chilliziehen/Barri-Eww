#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one driver and used on the runtime owner thread.
 * Device-level seam of image allocation, mirroring VulkanBufferAllocator. Tests inject a fake to
 * fail at a chosen step and observe cleanup.
 */
class VulkanImageAllocator {
public:
    virtual ~VulkanImageAllocator() = default;

    [[nodiscard]] virtual std::expected<VkImage, std::string_view> createImage(
        const VkImageCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual VkMemoryRequirements imageMemoryRequirements(
        VkImage image) noexcept = 0;

    [[nodiscard]] virtual std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) = 0;

    [[nodiscard]] virtual std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> bindImageMemory(
        VkImage image, VkDeviceMemory memory, std::uint64_t memoryOffset) = 0;

    virtual void destroyImage(VkImage image) noexcept = 0;

    virtual void freeMemory(VkDeviceMemory memory) noexcept = 0;
};

} // namespace BarriEww
