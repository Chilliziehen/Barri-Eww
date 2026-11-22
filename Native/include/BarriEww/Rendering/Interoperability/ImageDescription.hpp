#pragma once

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/Rendering/Resources/ImageDimension.hpp"
#include "BarriEww/Rendering/Resources/ResourceUsage.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ImageDescription64 record. The format uses the neutral catalog value,
 * never a backend format number, and the dimension is read as declared.
 */
struct ImageDescription {
    std::uint32_t m_format = 0u;
    std::uint32_t m_width = 0u;
    std::uint32_t m_height = 0u;
    std::uint32_t m_depth = 0u;
    std::uint32_t m_mipmap_level_count = 0u;
    std::uint32_t m_layer_count = 0u;
    std::uint32_t m_sample_count = 0u;
    Resources::ImageDimension m_dimension = Resources::ImageDimension::TWO_DIMENSIONAL;
    std::uint64_t m_usage_mask = 0u;

    /**
     * @return bool Whether the neutral format, extents, level counts and usages are usable
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (!isAssignedCommandStreamImageFormat(m_format)) {
            return false;
        }
        if (m_width == 0u || m_height == 0u || m_depth == 0u
            || m_mipmap_level_count == 0u || m_layer_count == 0u) {
            return false;
        }
        if (m_sample_count != 1u && m_sample_count != 2u && m_sample_count != 4u
            && m_sample_count != 8u) {
            return false;
        }
        return Resources::isKnownUsageMask(m_usage_mask);
    }
};

} // namespace BarriEww::Rendering::Interoperability
