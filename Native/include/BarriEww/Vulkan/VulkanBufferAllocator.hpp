#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one driver and used on the runtime owner thread.
 * Device-level seam of buffer allocation. The production implementation issues the real Vulkan
 * calls; tests inject a fake allocator that fails at a chosen step so cleanup can be verified
 * without a GPU.
 */
class VulkanBufferAllocator {
public:
    virtual ~VulkanBufferAllocator() = default;

    [[nodiscard]] virtual std::expected<VkBuffer, std::string_view> createBuffer(
        const VkBufferCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual VkMemoryRequirements bufferMemoryRequirements(
        VkBuffer buffer) noexcept = 0;

    [[nodiscard]] virtual std::expected<std::uint32_t, std::string_view> selectMemoryType(
        std::uint32_t typeBits, VkMemoryPropertyFlags requiredProperties) = 0;

    [[nodiscard]] virtual std::expected<VkDeviceMemory, std::string_view> allocateMemory(
        std::uint64_t byteSize, std::uint32_t memoryTypeIndex) = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> bindBufferMemory(
        VkBuffer buffer, VkDeviceMemory memory, std::uint64_t memoryOffset) = 0;

    virtual void destroyBuffer(VkBuffer buffer) noexcept = 0;

    virtual void freeMemory(VkDeviceMemory memory) noexcept = 0;
};

} // namespace BarriEww
