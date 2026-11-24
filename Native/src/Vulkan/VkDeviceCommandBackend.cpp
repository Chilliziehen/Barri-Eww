#include "BarriEww/Vulkan/VkDeviceCommandBackend.hpp"

namespace BarriEww {

VkDeviceCommandBackend::VkDeviceCommandBackend(VkDevice logicalDevice, VkQueue graphicsQueue)
    : m_logical_device(logicalDevice), m_graphics_queue(graphicsQueue) {
}

std::expected<VkCommandPool, std::string_view> VkDeviceCommandBackend::createPool(
    std::uint32_t queueFamilyIndex, VkCommandPoolCreateFlags flags) {
    VkCommandPoolCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    createInfo.flags = flags;
    createInfo.queueFamilyIndex = queueFamilyIndex;
    VkCommandPool pool = VK_NULL_HANDLE;
    if (vkCreateCommandPool(m_logical_device, &createInfo, nullptr, &pool) != VK_SUCCESS
        || pool == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateCommandPool failed");
    }
    return pool;
}

std::expected<VkCommandBuffer, std::string_view> VkDeviceCommandBackend::allocateBuffer(
    VkCommandPool pool, VkCommandBufferLevel level) {
    VkCommandBufferAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    allocateInfo.commandPool = pool;
    allocateInfo.level = level;
    allocateInfo.commandBufferCount = 1u;
    VkCommandBuffer buffer = VK_NULL_HANDLE;
    if (vkAllocateCommandBuffers(m_logical_device, &allocateInfo, &buffer) != VK_SUCCESS
        || buffer == VK_NULL_HANDLE) {
        return std::unexpected("vkAllocateCommandBuffers failed");
    }
    return buffer;
}

std::expected<void, std::string_view> VkDeviceCommandBackend::beginBuffer(
    VkCommandBuffer buffer, VkCommandBufferUsageFlags usage) {
    VkCommandBufferBeginInfo beginInfo{};
    beginInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    beginInfo.flags = usage;
    if (vkBeginCommandBuffer(buffer, &beginInfo) != VK_SUCCESS) {
        return std::unexpected("vkBeginCommandBuffer failed");
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VkDeviceCommandBackend::endBuffer(
    VkCommandBuffer buffer) {
    if (vkEndCommandBuffer(buffer) != VK_SUCCESS) {
        return std::unexpected("vkEndCommandBuffer failed");
    }
    return std::expected<void, std::string_view>{};
}

std::expected<VkFence, std::string_view> VkDeviceCommandBackend::createFence() {
    VkFenceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    VkFence fence = VK_NULL_HANDLE;
    if (vkCreateFence(m_logical_device, &createInfo, nullptr, &fence) != VK_SUCCESS
        || fence == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateFence failed");
    }
    return fence;
}

std::expected<void, std::string_view> VkDeviceCommandBackend::submit(
    VkCommandBuffer buffer, VkQueue queue, VkFence fence) {
    (void) m_graphics_queue;
    VkSubmitInfo submitInfo{};
    submitInfo.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    submitInfo.commandBufferCount = 1u;
    submitInfo.pCommandBuffers = &buffer;
    if (vkQueueSubmit(queue, 1u, &submitInfo, fence) != VK_SUCCESS) {
        return std::unexpected("vkQueueSubmit failed");
    }
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> VkDeviceCommandBackend::waitFence(
    VkFence fence, std::uint64_t timeoutNanoseconds) {
    if (vkWaitForFences(m_logical_device, 1u, &fence, VK_TRUE, timeoutNanoseconds)
        != VK_SUCCESS) {
        return std::unexpected("vkWaitForFences failed or timed out");
    }
    return std::expected<void, std::string_view>{};
}

std::expected<bool, std::string_view> VkDeviceCommandBackend::getFenceStatus(
    VkFence fence) {
    const VkResult result = vkGetFenceStatus(m_logical_device, fence);
    if (result == VK_SUCCESS) {
        return true;
    }
    if (result == VK_NOT_READY) {
        return false;
    }
    return std::unexpected("vkGetFenceStatus failed");
}

void VkDeviceCommandBackend::destroyFence(VkFence fence) noexcept {
    if (fence != VK_NULL_HANDLE) {
        vkDestroyFence(m_logical_device, fence, nullptr);
    }
}

void VkDeviceCommandBackend::freeBuffer(VkCommandPool pool,
                                        VkCommandBuffer buffer) noexcept {
    if (buffer != VK_NULL_HANDLE) {
        vkFreeCommandBuffers(m_logical_device, pool, 1u, &buffer);
    }
}

void VkDeviceCommandBackend::destroyPool(VkCommandPool pool) noexcept {
    if (pool != VK_NULL_HANDLE) {
        vkDestroyCommandPool(m_logical_device, pool, nullptr);
    }
}

} // namespace BarriEww
