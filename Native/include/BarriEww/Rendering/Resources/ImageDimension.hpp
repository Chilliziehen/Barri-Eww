#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Resources {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Declared image dimensionality; it is never inferred from extents being one.
 */
enum class ImageDimension : std::uint8_t {
    ONE_DIMENSIONAL = 1,
    TWO_DIMENSIONAL = 2,
    THREE_DIMENSIONAL = 3
};

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<ImageDimension> Matching dimension, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ImageDimension> imageDimensionFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ImageDimension::ONE_DIMENSIONAL;
        case 2: return ImageDimension::TWO_DIMENSIONAL;
        case 3: return ImageDimension::THREE_DIMENSIONAL;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Resources
