#pragma once

#include "BarriEww/Rendering/Interoperability/Sampler.hpp"
#include "BarriEww/Vulkan/VulkanSamplerBackend.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread.
 * Creates the Vulkan sampler of one neutral sampler record. The caller keeps the handle and hands
 * it back to release(); the allocator itself holds nothing.
 */
class VulkanSamplerAllocator {
public:
    explicit VulkanSamplerAllocator(VulkanSamplerBackend& backend) : m_backend(backend) {
    }

    /**
     * @param const Rendering::Interoperability::Sampler& sampler Neutral sampler record
     * @return std::expected<VkSampler, std::string_view> Created sampler, or a stable reason
     */
    [[nodiscard]] std::expected<VkSampler, std::string_view> create(
        const Rendering::Interoperability::Sampler& sampler);

    /**
     * @param VkSampler& sampler Sampler to destroy; cleared to VK_NULL_HANDLE
     */
    void release(VkSampler& sampler) noexcept;

private:
    VulkanSamplerBackend& m_backend;
};

} // namespace BarriEww
