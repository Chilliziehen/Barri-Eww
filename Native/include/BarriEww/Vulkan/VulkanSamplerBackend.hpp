#pragma once

#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one allocator; every call runs on the owner thread.
 * Device-level seam of sampler creation. The production implementation issues the real calls;
 * tests inject a fake so recording stays device-free.
 */
class VulkanSamplerBackend {
public:
    virtual ~VulkanSamplerBackend() = default;

    /**
     * @param const VkSamplerCreateInfo& createInfo Filled create info
     * @return std::expected<VkSampler, std::string_view> Created sampler, or a stable reason
     */
    [[nodiscard]] virtual std::expected<VkSampler, std::string_view> createSampler(
        const VkSamplerCreateInfo& createInfo) = 0;

    /**
     * @param VkSampler sampler Sampler created by this backend
     */
    virtual void destroySampler(VkSampler sampler) noexcept = 0;
};

} // namespace BarriEww
