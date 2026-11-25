#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one command pool and used on the runtime owner thread.
 * Device-level seam of one-shot command submission. The production implementation issues the real
 * Vulkan calls; tests inject a fake backend to verify ordering and cleanup without a GPU.
 */
class VulkanCommandBackend {
public:
    virtual ~VulkanCommandBackend() = default;

    /**
     * @return VkDevice Borrowed device that owns every object this backend creates
     */
    [[nodiscard]] virtual VkDevice logicalDevice() const noexcept = 0;

    [[nodiscard]] virtual std::expected<VkCommandPool, std::string_view> createPool(
        std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) = 0;

    [[nodiscard]] virtual std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> beginBuffer(
        VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> endBuffer(
        VkCommandBuffer buffer) = 0;

    [[nodiscard]] virtual std::expected<VkFence, std::string_view> createFence() = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> submit(
        VkCommandBuffer buffer, VkQueue queue, VkFence fence) = 0;

    [[nodiscard]] virtual std::expected<void, std::string_view> waitFence(
        VkFence fence, std::uint64_t timeoutNanoseconds) = 0;

    /**
     * @param VkFence fence Fence to test
     * @return std::expected<bool, std::string_view> Whether it signalled, or a query failure
     */
    [[nodiscard]] virtual std::expected<bool, std::string_view> getFenceStatus(
        VkFence fence) = 0;

    virtual void destroyFence(VkFence fence) noexcept = 0;

    virtual void freeBuffer(VkCommandPool pool, VkCommandBuffer buffer) noexcept = 0;

    virtual void destroyPool(VkCommandPool pool) noexcept = 0;
};

} // namespace BarriEww
