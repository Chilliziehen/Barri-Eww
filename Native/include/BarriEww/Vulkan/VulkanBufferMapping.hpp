#pragma once

#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>
#include <optional>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure functions; safe to call from any thread.
 * Maps neutral buffer usage bits and memory kinds onto Vulkan flags. Unknown neutral bits are
 * rejected instead of silently ignored, and an empty neutral mask is rejected because a Vulkan
 * buffer needs at least one usage bit.
 *
 * @param std::uint64_t usageMask Neutral usage mask of one buffer
 * @return std::optional<VkBufferUsageFlags> Vulkan usage flags, or nullopt when unsupported
 */
[[nodiscard]] std::optional<VkBufferUsageFlags> mapBufferUsageMask(
    std::uint64_t usageMask) noexcept;

/**
 * @note ThreadSafety: Pure function; safe to call from any thread.
 * Memory property set the driver requires for one neutral memory kind.
 *
 * @param std::uint32_t memoryKind Neutral memory kind code
 * @return std::optional<VkMemoryPropertyFlags> Required properties, or nullopt when unknown
 */
[[nodiscard]] std::optional<VkMemoryPropertyFlags> bufferMemoryProperties(
    std::uint32_t memoryKind) noexcept;

/**
 * @note ThreadSafety: Pure function over the borrowed memory properties.
 * Chooses the first memory type that both the buffer allows and that satisfies the required
 * property set. Physical-device memory types are never inferred from the kind alone.
 *
 * @param const VkPhysicalDeviceMemoryProperties& memoryProperties Borrowed properties
 * @param std::uint32_t typeBits Memory type bits returned by the buffer requirements
 * @param VkMemoryPropertyFlags requiredProperties Properties the allocation must provide
 * @return std::optional<std::uint32_t> Selected memory type index, or nullopt when none fits
 */
[[nodiscard]] std::optional<std::uint32_t> selectMemoryTypeIndex(
    const VkPhysicalDeviceMemoryProperties& memoryProperties, std::uint32_t typeBits,
    VkMemoryPropertyFlags requiredProperties) noexcept;

} // namespace BarriEww
