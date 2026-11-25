#pragma once

#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device and queue; every call runs on the owner thread.
 * Production command backend: real command pools, one-time command buffers, fences and queue
 * submission on the borrowed graphics queue.
 */
class VkDeviceCommandBackend final : public VulkanCommandBackend {
public:
    VkDeviceCommandBackend(VkDevice logicalDevice, VkQueue graphicsQueue);

    [[nodiscard]] VkDevice logicalDevice() const noexcept override { return m_logical_device; }

    [[nodiscard]] std::expected<VkCommandPool, std::string_view> createPool(
        std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) override;

    [[nodiscard]] std::expected<VkCommandBuffer, std::string_view> allocateBuffer(
        VkCommandPool pool, VkCommandBufferLevel level) override;

    [[nodiscard]] std::expected<void, std::string_view> beginBuffer(
        VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) override;

    [[nodiscard]] std::expected<void, std::string_view> endBuffer(
        VkCommandBuffer buffer) override;

    [[nodiscard]] std::expected<VkFence, std::string_view> createFence() override;

    [[nodiscard]] std::expected<void, std::string_view> submit(
        VkCommandBuffer buffer, VkQueue queue, VkFence fence) override;

    [[nodiscard]] std::expected<void, std::string_view> waitFence(
        VkFence fence, std::uint64_t timeoutNanoseconds) override;

    [[nodiscard]] std::expected<bool, std::string_view> getFenceStatus(
        VkFence fence) override;

    void destroyFence(VkFence fence) noexcept override;

    void freeBuffer(VkCommandPool pool, VkCommandBuffer buffer) noexcept override;

    void destroyPool(VkCommandPool pool) noexcept override;

private:
    VkDevice m_logical_device;
    VkQueue m_graphics_queue;
};

} // namespace BarriEww
