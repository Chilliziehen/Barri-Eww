#pragma once

#include "BarriEww/Vulkan/VulkanDescriptorMapping.hpp"

#include <cstdint>
#include <expected>
#include <span>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one allocator and used on the owner thread.
 * Device-level seam of descriptor allocation. The production implementation issues the real calls;
 * tests inject a fake that fails at a chosen step and observes cleanup.
 */
class VulkanDescriptorBackend {
public:
    virtual ~VulkanDescriptorBackend() = default;

    [[nodiscard]] virtual std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) = 0;

    [[nodiscard]] virtual std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) = 0;

    virtual void destroyPool(VkDescriptorPool pool) noexcept = 0;

    virtual void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept = 0;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Owned handles of one allocated descriptor set: its layout, its dedicated pool and the set.
 */
struct VulkanDescriptorSetHandles {
    VkDescriptorSetLayout m_layout = VK_NULL_HANDLE;
    VkDescriptorPool m_pool = VK_NULL_HANDLE;
    VkDescriptorSet m_set = VK_NULL_HANDLE;
};

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread.
 * Allocates one descriptor set with a dedicated pool for a neutral binding layout. Every failure
 * destroys exactly the objects created so far, so a failed allocation never leaks a set layout or a
 * pool; release() destroys both and clears the handles.
 */
class VulkanDescriptorAllocator {
public:
    explicit VulkanDescriptorAllocator(VulkanDescriptorBackend& backend) : m_backend(backend) {
    }

    /**
     * @param std::span<const VulkanDescriptorBindingInput> bindings Neutral bindings
     * @param std::uint32_t pushConstantByteCount Push constant range size, or zero
     * @return std::expected<VulkanDescriptorSetHandles, std::string_view> Allocated handles, or a
     *         stable reason after a full rollback
     */
    [[nodiscard]] std::expected<VulkanDescriptorSetHandles, std::string_view> allocate(
        std::span<const VulkanDescriptorBindingInput> bindings,
        std::uint32_t pushConstantByteCount);

    /**
     * @param VulkanDescriptorSetHandles& handles Handles to destroy
     */
    void release(VulkanDescriptorSetHandles& handles) noexcept;

private:
    VulkanDescriptorBackend& m_backend;
};

} // namespace BarriEww
