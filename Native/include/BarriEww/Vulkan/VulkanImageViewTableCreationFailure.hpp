#pragma once

#include <cstdint>

#include "BarriEww/Vulkan/VulkanImageViewTableCreationError.hpp"

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One image-view materialization failure: stable category, the failing view
 *        slot, its source image slot and the raw VkResult where a Vulkan call occurred.
 */
struct VulkanImageViewTableCreationFailure {
    VulkanImageViewTableCreationError m_error;
    std::uint32_t m_imageViewSlotIndex;
    std::uint32_t m_sourceImageSlotIndex;
    std::int32_t m_resultValue;
};

} // namespace BarriEww
