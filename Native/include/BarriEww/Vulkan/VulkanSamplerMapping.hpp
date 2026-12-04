#pragma once

#include "BarriEww/Rendering/Interoperability/Sampler.hpp"

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Builds one VkSamplerCreateInfo from the neutral sampler record. Every neutral value must map onto
 * the baseline Vulkan catalog: an unknown filter, address mode or border colour, or anisotropy with
 * a nearest filter, is rejected instead of guessed.
 *
 * @param const Rendering::Interoperability::Sampler& sampler Neutral sampler record
 * @param VkSamplerCreateInfo& createInfo Receives the Vulkan create info
 * @return bool Whether the record is encodable
 */
[[nodiscard]] bool buildSamplerCreateInfo(
    const Rendering::Interoperability::Sampler& sampler, VkSamplerCreateInfo& createInfo) noexcept;

} // namespace BarriEww
