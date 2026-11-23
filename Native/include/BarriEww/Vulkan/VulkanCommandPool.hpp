#pragma once

#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"

#include <cstdint>
#include <expected>
#include <functional>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on its owner thread; one submission at a time.
 * One-shot command submission: lazily creates the pool, allocates a primary buffer, runs the
 * recorder callback between begin/end, submits to the graphics queue and waits on a fence. Every
 * step destroys exactly the objects created so far when it fails, so a failed submission never
 * leaves a half-recorded command stream or an unsignalled fence behind.
 */
class VulkanCommandPool {
public:
    using CommandRecorder =
        std::function<std::expected<void, std::string_view>(VkCommandBuffer)>;

    VulkanCommandPool(VulkanCommandBackend& backend, std::uint32_t queueFamilyIndex,
                      VkQueue queue);

    ~VulkanCommandPool();

    VulkanCommandPool(const VulkanCommandPool&) = delete;
    VulkanCommandPool& operator=(const VulkanCommandPool&) = delete;

    /**
     * @param CommandRecorder& recorder Callback that records every command
     * @param std::uint64_t timeoutNanoseconds Fence wait budget
     * @return std::expected<void, std::string_view> Success, or the first failing step
     */
    [[nodiscard]] std::expected<void, std::string_view> execute(
        const CommandRecorder& recorder, std::uint64_t timeoutNanoseconds);

    /**
     * @return bool Whether the pool was created
     */
    [[nodiscard]] bool hasPool() const noexcept;

private:
    [[nodiscard]] std::expected<VkCommandPool, std::string_view> requirePool();

    VulkanCommandBackend& m_backend;
    std::uint32_t m_queue_family_index;
    VkQueue m_queue;
    VkCommandPool m_pool = VK_NULL_HANDLE;
};

} // namespace BarriEww
