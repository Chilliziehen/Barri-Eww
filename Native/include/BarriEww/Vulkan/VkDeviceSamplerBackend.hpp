#pragma once

#include "BarriEww/Vulkan/VulkanSamplerBackend.hpp"

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Borrows one logical device; every call runs on the owner thread.
 * Production sampler backend issuing the real create and destroy calls.
 */
class VkDeviceSamplerBackend final : public VulkanSamplerBackend {
public:
    explicit VkDeviceSamplerBackend(VkDevice logicalDevice) : m_logical_device(logicalDevice) {
    }

    [[nodiscard]] std::expected<VkSampler, std::string_view> createSampler(
        const VkSamplerCreateInfo& createInfo) override;

    void destroySampler(VkSampler sampler) noexcept override;

private:
    VkDevice m_logical_device;
};

} // namespace BarriEww
