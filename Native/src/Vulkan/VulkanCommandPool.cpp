#include "BarriEww/Vulkan/VulkanCommandPool.hpp"

namespace BarriEww {

VulkanCommandPool::VulkanCommandPool(VulkanCommandBackend& backend,
                                     std::uint32_t queueFamilyIndex, VkQueue queue)
    : m_backend(backend), m_queue_family_index(queueFamilyIndex), m_queue(queue) {
}

VulkanCommandPool::~VulkanCommandPool() {
    if (m_pool != VK_NULL_HANDLE) {
        m_backend.destroyPool(m_pool);
    }
}

std::expected<VkCommandPool, std::string_view> VulkanCommandPool::requirePool() {
    if (m_pool != VK_NULL_HANDLE) {
        return m_pool;
    }
    auto createdPool = m_backend.createPool(
        m_queue_family_index, VK_COMMAND_POOL_CREATE_TRANSIENT_BIT);
    if (!createdPool.has_value()) {
        return std::unexpected(createdPool.error());
    }
    m_pool = createdPool.value();
    return m_pool;
}

bool VulkanCommandPool::hasPool() const noexcept {
    return m_pool != VK_NULL_HANDLE;
}

std::expected<void, std::string_view> VulkanCommandPool::execute(
    const CommandRecorder& recorder, std::uint64_t timeoutNanoseconds) {
    auto pool = requirePool();
    if (!pool.has_value()) {
        return std::unexpected(pool.error());
    }
    auto buffer = m_backend.allocateBuffer(pool.value(), VK_COMMAND_BUFFER_LEVEL_PRIMARY);
    if (!buffer.has_value()) {
        return std::unexpected(buffer.error());
    }
    bool isBufferRecording = false;
    auto beginResult = m_backend.beginBuffer(
        buffer.value(), VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
    if (!beginResult.has_value()) {
        m_backend.freeBuffer(pool.value(), buffer.value());
        return std::unexpected(beginResult.error());
    }
    isBufferRecording = true;
    const auto recordResult = recorder(buffer.value());
    if (!recordResult.has_value()) {
        m_backend.endBuffer(buffer.value());
        m_backend.freeBuffer(pool.value(), buffer.value());
        return std::unexpected(recordResult.error());
    }
    auto endResult = m_backend.endBuffer(buffer.value());
    if (!endResult.has_value()) {
        m_backend.freeBuffer(pool.value(), buffer.value());
        return std::unexpected(endResult.error());
    }
    isBufferRecording = false;
    auto fence = m_backend.createFence();
    if (!fence.has_value()) {
        m_backend.freeBuffer(pool.value(), buffer.value());
        return std::unexpected(fence.error());
    }
    auto submitResult = m_backend.submit(buffer.value(), m_queue, fence.value());
    if (!submitResult.has_value()) {
        m_backend.destroyFence(fence.value());
        m_backend.freeBuffer(pool.value(), buffer.value());
        return std::unexpected(submitResult.error());
    }
    auto waitResult = m_backend.waitFence(fence.value(), timeoutNanoseconds);
    m_backend.destroyFence(fence.value());
    m_backend.freeBuffer(pool.value(), buffer.value());
    if (!waitResult.has_value()) {
        return std::unexpected(waitResult.error());
    }
    (void) isBufferRecording;
    return std::expected<void, std::string_view>{};
}

} // namespace BarriEww
