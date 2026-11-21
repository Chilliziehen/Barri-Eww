#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Coordinate system of one resource range. Values are explicit protocol codes.
 */
enum class ResourceRangeKind : std::uint8_t {
    BUFFER_BYTES = 1,
    IMAGE_SUBRESOURCES = 2
};

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<ResourceRangeKind> Matching kind, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ResourceRangeKind> resourceRangeKindFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ResourceRangeKind::BUFFER_BYTES;
        case 2: return ResourceRangeKind::IMAGE_SUBRESOURCES;
        default: return std::nullopt;
    }
}

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Half-open range of one resource. Buffer ranges are byte intervals; image ranges are boxes over
 * aspect, mip level and array layer. A range never names a resource and never owns memory.
 */
struct ResourceRange {
    static constexpr std::uint32_t m_color_aspect_mask = 1u;
    static constexpr std::uint32_t m_depth_aspect_mask = 2u;
    static constexpr std::uint32_t m_stencil_aspect_mask = 4u;
    static constexpr std::uint32_t m_all_image_aspect_mask =
        m_color_aspect_mask | m_depth_aspect_mask | m_stencil_aspect_mask;

    ResourceRangeKind m_kind = ResourceRangeKind::BUFFER_BYTES;
    std::uint32_t m_aspect_mask = 0u;
    std::uint32_t m_base_mipmap_level = 0u;
    std::uint32_t m_mipmap_level_count = 0u;
    std::uint32_t m_base_array_layer = 0u;
    std::uint32_t m_array_layer_count = 0u;
    std::uint64_t m_byte_offset = 0u;
    std::uint64_t m_byte_length = 0u;

    /**
     * @return bool Whether a buffer range carries no image coordinate and a positive length
     */
    [[nodiscard]] constexpr bool isBufferRange() const noexcept {
        return m_kind == ResourceRangeKind::BUFFER_BYTES && m_aspect_mask == 0u
            && m_base_mipmap_level == 0u && m_mipmap_level_count == 0u
            && m_base_array_layer == 0u && m_array_layer_count == 0u
            && m_byte_length != 0u;
    }

    /**
     * @return bool Whether an image range carries a valid aspect box and no byte coordinates
     */
    [[nodiscard]] constexpr bool isImageRange() const noexcept {
        return m_kind == ResourceRangeKind::IMAGE_SUBRESOURCES && m_aspect_mask != 0u
            && (m_aspect_mask & ~m_all_image_aspect_mask) == 0u
            && m_mipmap_level_count != 0u && m_array_layer_count != 0u
            && m_byte_offset == 0u && m_byte_length == 0u;
    }

    /**
     * @return bool Whether the range is valid for its own kind
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return isBufferRange() || isImageRange();
    }

    friend constexpr bool operator==(const ResourceRange& leftRange,
                                     const ResourceRange& rightRange) noexcept {
        return leftRange.m_kind == rightRange.m_kind
            && leftRange.m_aspect_mask == rightRange.m_aspect_mask
            && leftRange.m_base_mipmap_level == rightRange.m_base_mipmap_level
            && leftRange.m_mipmap_level_count == rightRange.m_mipmap_level_count
            && leftRange.m_base_array_layer == rightRange.m_base_array_layer
            && leftRange.m_array_layer_count == rightRange.m_array_layer_count
            && leftRange.m_byte_offset == rightRange.m_byte_offset
            && leftRange.m_byte_length == rightRange.m_byte_length;
    }
};

} // namespace BarriEww::Rendering::Foundation
