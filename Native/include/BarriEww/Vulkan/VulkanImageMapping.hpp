#pragma once

#include "BarriEww/Rendering/Interoperability/ResourceDriver.hpp"

#include <cstdint>
#include <optional>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure functions; safe to call from any thread.
 * Maps a neutral image usage mask onto VkImageUsageFlags. Host and presentation usages are not
 * valid for owned images in the baseline protocol and are rejected instead of guessed.
 *
 * @param std::uint64_t usageMask Neutral image usage mask
 * @return std::optional<VkImageUsageFlags> Vulkan flags, or nullopt when unsupported
 */
[[nodiscard]] std::optional<VkImageUsageFlags> mapImageUsageMask(
    std::uint64_t usageMask) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Maps the declared neutral dimension onto the Vulkan image type.
 *
 * @param std::uint32_t dimension Neutral dimension code (1D/2D/3D)
 * @return std::optional<VkImageType> Vulkan image type, or nullopt when unknown
 */
[[nodiscard]] std::optional<VkImageType> mapImageType(std::uint32_t dimension) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Maps a neutral sample count onto its Vulkan flag.
 *
 * @param std::uint32_t sampleCount Neutral sample count
 * @return std::optional<VkSampleCountFlagBits> Vulkan sample flags, or nullopt when unsupported
 */
[[nodiscard]] std::optional<VkSampleCountFlagBits> mapImageSampleCount(
    std::uint32_t sampleCount) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Builds the complete VkImageCreateInfo for one validated neutral description. Array layers only
 * apply to two-dimensional images; three-dimensional images keep one layer.
 *
 * @param Rendering::Interoperability::ResourceDriver::ImageAllocationRequest& request Neutral image
 * @param VkImageUsageFlags usageFlags Mapped usage flags
 * @return std::optional<VkImageCreateInfo> Create info, or nullopt when a field is unsupported
 */
[[nodiscard]] std::optional<VkImageCreateInfo> createImageCreateInfo(
    const Rendering::Interoperability::ResourceDriver::ImageAllocationRequest& request,
    VkImageUsageFlags usageFlags) noexcept;

} // namespace BarriEww
