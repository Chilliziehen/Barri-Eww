#include "BarriEww/Vulkan/VkDeviceSamplerBackend.hpp"

namespace BarriEww {

std::expected<VkSampler, std::string_view> VkDeviceSamplerBackend::createSampler(
    const VkSamplerCreateInfo& createInfo) {
    VkSampler sampler = VK_NULL_HANDLE;
    if (vkCreateSampler(m_logical_device, &createInfo, nullptr, &sampler) != VK_SUCCESS
        || sampler == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateSampler failed");
    }
    return sampler;
}

void VkDeviceSamplerBackend::destroySampler(VkSampler sampler) noexcept {
    if (sampler != VK_NULL_HANDLE) {
        vkDestroySampler(m_logical_device, sampler, nullptr);
    }
}

} // namespace BarriEww
