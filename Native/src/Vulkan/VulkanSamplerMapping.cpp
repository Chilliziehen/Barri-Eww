#include "BarriEww/Vulkan/VulkanSamplerMapping.hpp"

#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

#include <optional>

namespace BarriEww {
namespace {

using Rendering::Bindings::SamplerAddressMode;
using Rendering::Bindings::SamplerBorderColor;
using Rendering::Bindings::SamplerFilter;
using Rendering::Interoperability::Sampler;

std::optional<VkFilter> mapSamplerFilter(SamplerFilter filter) noexcept {
    switch (filter) {
        case SamplerFilter::NEAREST: return VK_FILTER_NEAREST;
        case SamplerFilter::LINEAR: return VK_FILTER_LINEAR;
    }
    return std::nullopt;
}

std::optional<VkSamplerMipmapMode> mapSamplerMipmapMode(SamplerFilter mode) noexcept {
    switch (mode) {
        case SamplerFilter::NEAREST: return VK_SAMPLER_MIPMAP_MODE_NEAREST;
        case SamplerFilter::LINEAR: return VK_SAMPLER_MIPMAP_MODE_LINEAR;
    }
    return std::nullopt;
}

std::optional<VkSamplerAddressMode> mapSamplerAddressMode(SamplerAddressMode mode) noexcept {
    switch (mode) {
        case SamplerAddressMode::REPEAT: return VK_SAMPLER_ADDRESS_MODE_REPEAT;
        case SamplerAddressMode::MIRRORED_REPEAT:
            return VK_SAMPLER_ADDRESS_MODE_MIRRORED_REPEAT;
        case SamplerAddressMode::CLAMP_TO_EDGE: return VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        case SamplerAddressMode::CLAMP_TO_BORDER: return VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER;
    }
    return std::nullopt;
}

std::optional<VkBorderColor> mapSamplerBorderColor(SamplerBorderColor colour) noexcept {
    switch (colour) {
        case SamplerBorderColor::TRANSPARENT_BLACK: return VK_BORDER_COLOR_FLOAT_TRANSPARENT_BLACK;
        case SamplerBorderColor::OPAQUE_BLACK: return VK_BORDER_COLOR_FLOAT_OPAQUE_BLACK;
        case SamplerBorderColor::OPAQUE_WHITE: return VK_BORDER_COLOR_FLOAT_OPAQUE_WHITE;
    }
    return std::nullopt;
}

} // namespace

bool buildSamplerCreateInfo(const Sampler& sampler, VkSamplerCreateInfo& createInfo) noexcept {
    const std::optional<VkFilter> minFilter = mapSamplerFilter(sampler.m_min_filter);
    const std::optional<VkFilter> magFilter = mapSamplerFilter(sampler.m_mag_filter);
    const std::optional<VkSamplerMipmapMode> mipmapMode =
        mapSamplerMipmapMode(sampler.m_mipmap_mode);
    const std::optional<VkSamplerAddressMode> addressU =
        mapSamplerAddressMode(sampler.m_address_u);
    const std::optional<VkSamplerAddressMode> addressV =
        mapSamplerAddressMode(sampler.m_address_v);
    const std::optional<VkSamplerAddressMode> addressW =
        mapSamplerAddressMode(sampler.m_address_w);
    const std::optional<VkBorderColor> borderColor = mapSamplerBorderColor(sampler.m_border_color);
    /* Vulkan requires linear filters whenever anisotropy is on. */
    const bool hasLinearFilters = minFilter == VK_FILTER_LINEAR && magFilter == VK_FILTER_LINEAR;
    if (!minFilter.has_value() || !magFilter.has_value() || !mipmapMode.has_value()
        || !addressU.has_value() || !addressV.has_value() || !addressW.has_value()
        || !borderColor.has_value() || !sampler.isValid()
        || (sampler.m_anisotropy_enabled && !hasLinearFilters)) {
        return false;
    }
    createInfo = VkSamplerCreateInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
    createInfo.magFilter = magFilter.value();
    createInfo.minFilter = minFilter.value();
    createInfo.mipmapMode = mipmapMode.value();
    createInfo.addressModeU = addressU.value();
    createInfo.addressModeV = addressV.value();
    createInfo.addressModeW = addressW.value();
    createInfo.mipLodBias = sampler.m_level_bias;
    createInfo.anisotropyEnable = sampler.m_anisotropy_enabled ? VK_TRUE : VK_FALSE;
    createInfo.maxAnisotropy = sampler.m_maximum_anisotropy;
    createInfo.compareEnable = sampler.m_comparison_enabled ? VK_TRUE : VK_FALSE;
    createInfo.compareOp = sampler.m_comparison_enabled
        ? mapCommandStreamCompareOperation(sampler.m_comparison_operation)
        : VK_COMPARE_OP_ALWAYS;
    createInfo.minLod = sampler.m_minimum_level;
    createInfo.maxLod = sampler.m_maximum_level;
    createInfo.borderColor = borderColor.value();
    createInfo.unnormalizedCoordinates = VK_FALSE;
    return true;
}

} // namespace BarriEww
