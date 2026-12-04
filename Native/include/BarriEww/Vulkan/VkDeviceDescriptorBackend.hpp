#pragma once

#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"

#include <expected>
#include <span>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the owner thread.
 * Production descriptor backend issuing the real layout, pool and set calls.
 */
class VkDeviceDescriptorBackend final : public VulkanDescriptorBackend {
public:
    explicit VkDeviceDescriptorBackend(VkDevice logicalDevice)
        : m_logical_device(logicalDevice) {
    }

    [[nodiscard]] std::expected<VkDescriptorSetLayout, std::string_view> createSetLayout(
        const VkDescriptorSetLayoutCreateInfo& createInfo) override;

    [[nodiscard]] std::expected<VkDescriptorPool, std::string_view> createPool(
        const VkDescriptorPoolCreateInfo& createInfo) override;

    [[nodiscard]] std::expected<VkDescriptorSet, std::string_view> allocateSet(
        VkDescriptorPool pool, VkDescriptorSetLayout setLayout) override;

    void updateDescriptorSets(std::span<const VkWriteDescriptorSet> writes) override;

    void destroyPool(VkDescriptorPool pool) noexcept override;

    void destroySetLayout(VkDescriptorSetLayout setLayout) noexcept override;

private:
    VkDevice m_logical_device;
};

} // namespace BarriEww
