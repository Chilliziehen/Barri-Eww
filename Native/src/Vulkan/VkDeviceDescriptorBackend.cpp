#include "BarriEww/Vulkan/VkDeviceDescriptorBackend.hpp"

namespace BarriEww {

std::expected<VkDescriptorSetLayout, std::string_view>
VkDeviceDescriptorBackend::createSetLayout(const VkDescriptorSetLayoutCreateInfo& createInfo) {
    VkDescriptorSetLayout setLayout = VK_NULL_HANDLE;
    if (vkCreateDescriptorSetLayout(m_logical_device, &createInfo, nullptr, &setLayout)
            != VK_SUCCESS
        || setLayout == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateDescriptorSetLayout failed");
    }
    return setLayout;
}

std::expected<VkDescriptorPool, std::string_view> VkDeviceDescriptorBackend::createPool(
    const VkDescriptorPoolCreateInfo& createInfo) {
    VkDescriptorPool pool = VK_NULL_HANDLE;
    if (vkCreateDescriptorPool(m_logical_device, &createInfo, nullptr, &pool) != VK_SUCCESS
        || pool == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateDescriptorPool failed");
    }
    return pool;
}

std::expected<VkDescriptorSet, std::string_view> VkDeviceDescriptorBackend::allocateSet(
    VkDescriptorPool pool, VkDescriptorSetLayout setLayout) {
    VkDescriptorSetAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
    allocateInfo.descriptorPool = pool;
    allocateInfo.descriptorSetCount = 1u;
    allocateInfo.pSetLayouts = &setLayout;
    VkDescriptorSet descriptorSet = VK_NULL_HANDLE;
    if (vkAllocateDescriptorSets(m_logical_device, &allocateInfo, &descriptorSet) != VK_SUCCESS
        || descriptorSet == VK_NULL_HANDLE) {
        return std::unexpected("vkAllocateDescriptorSets failed");
    }
    return descriptorSet;
}

void VkDeviceDescriptorBackend::updateDescriptorSets(
    std::span<const VkWriteDescriptorSet> writes) {
    vkUpdateDescriptorSets(m_logical_device, static_cast<std::uint32_t>(writes.size()),
                           writes.empty() ? nullptr : writes.data(), 0u, nullptr);
}

void VkDeviceDescriptorBackend::destroyPool(VkDescriptorPool pool) noexcept {
    if (pool != VK_NULL_HANDLE) {
        vkDestroyDescriptorPool(m_logical_device, pool, nullptr);
    }
}

void VkDeviceDescriptorBackend::destroySetLayout(VkDescriptorSetLayout setLayout) noexcept {
    if (setLayout != VK_NULL_HANDLE) {
        vkDestroyDescriptorSetLayout(m_logical_device, setLayout, nullptr);
    }
}

} // namespace BarriEww
