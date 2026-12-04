#include "BarriEww/Vulkan/VulkanSamplerAllocator.hpp"

#include "BarriEww/Vulkan/VulkanSamplerMapping.hpp"

namespace BarriEww {

std::expected<VkSampler, std::string_view> VulkanSamplerAllocator::create(
    const Rendering::Interoperability::Sampler& sampler) {
    VkSamplerCreateInfo createInfo{};
    if (!buildSamplerCreateInfo(sampler, createInfo)) {
        return std::unexpected("sampler state is outside the neutral catalog");
    }
    return m_backend.createSampler(createInfo);
}

void VulkanSamplerAllocator::release(VkSampler& sampler) noexcept {
    if (sampler != VK_NULL_HANDLE) {
        m_backend.destroySampler(sampler);
        sampler = VK_NULL_HANDLE;
    }
}

} // namespace BarriEww
