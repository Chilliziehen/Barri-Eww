#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"

#include <array>
#include <vector>

namespace BarriEww {

std::expected<VulkanDescriptorSetHandles, std::string_view>
VulkanDescriptorAllocator::allocate(std::span<const VulkanDescriptorBindingInput> bindings,
                                    std::uint32_t pushConstantByteCount) {
    if (bindings.empty()) {
        return std::unexpected("descriptor layout needs at least one binding");
    }
    std::vector<VkDescriptorSetLayoutBinding> layoutBindings;
    layoutBindings.reserve(bindings.size());
    for (const VulkanDescriptorBindingInput& binding : bindings) {
        const std::optional<VkDescriptorSetLayoutBinding> layoutBinding =
            buildDescriptorSetLayoutBinding(binding);
        if (!layoutBinding.has_value()) {
            return std::unexpected("descriptor binding has an unknown kind, stage or count");
        }
        layoutBindings.push_back(layoutBinding.value());
    }
    VkDescriptorSetLayoutCreateInfo layoutCreateInfo{};
    layoutCreateInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    layoutCreateInfo.bindingCount = static_cast<std::uint32_t>(layoutBindings.size());
    layoutCreateInfo.pBindings = layoutBindings.data();
    auto createdLayout = m_backend.createSetLayout(layoutCreateInfo);
    if (!createdLayout.has_value()) {
        return std::unexpected(createdLayout.error());
    }
    VulkanDescriptorSetHandles handles;
    handles.m_layout = createdLayout.value();

    std::array<VkDescriptorPoolSize, 6> poolSizes{};
    std::uint32_t poolSizeCount = 0u;
    for (const VkDescriptorSetLayoutBinding& layoutBinding : layoutBindings) {
        bool isMerged = false;
        for (std::uint32_t sizeIndex = 0u; sizeIndex < poolSizeCount; ++sizeIndex) {
            if (poolSizes[sizeIndex].type == layoutBinding.descriptorType) {
                poolSizes[sizeIndex].descriptorCount += layoutBinding.descriptorCount;
                isMerged = true;
                break;
            }
        }
        if (!isMerged) {
            poolSizes[poolSizeCount].type = layoutBinding.descriptorType;
            poolSizes[poolSizeCount].descriptorCount = layoutBinding.descriptorCount;
            ++poolSizeCount;
        }
    }
    VkDescriptorPoolCreateInfo poolCreateInfo{};
    poolCreateInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
    poolCreateInfo.maxSets = 1u;
    poolCreateInfo.poolSizeCount = poolSizeCount;
    poolCreateInfo.pPoolSizes = poolSizes.data();
    auto createdPool = m_backend.createPool(poolCreateInfo);
    if (!createdPool.has_value()) {
        m_backend.destroySetLayout(handles.m_layout);
        return std::unexpected(createdPool.error());
    }
    handles.m_pool = createdPool.value();
    auto allocatedSet = m_backend.allocateSet(handles.m_pool, handles.m_layout);
    if (!allocatedSet.has_value()) {
        m_backend.destroyPool(handles.m_pool);
        m_backend.destroySetLayout(handles.m_layout);
        return std::unexpected(allocatedSet.error());
    }
    handles.m_set = allocatedSet.value();
    (void) pushConstantByteCount;
    return handles;
}

void VulkanDescriptorAllocator::release(VulkanDescriptorSetHandles& handles) noexcept {
    if (handles.m_pool != VK_NULL_HANDLE) {
        m_backend.destroyPool(handles.m_pool);
        handles.m_pool = VK_NULL_HANDLE;
    }
    if (handles.m_layout != VK_NULL_HANDLE) {
        m_backend.destroySetLayout(handles.m_layout);
        handles.m_layout = VK_NULL_HANDLE;
    }
    handles.m_set = VK_NULL_HANDLE;
}

} // namespace BarriEww
