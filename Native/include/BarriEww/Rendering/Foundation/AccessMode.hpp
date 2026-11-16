#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * How one declared access touches a resource partition.
 */
enum class AccessMode : std::uint8_t {
    READ = 1,
    WRITE = 2,
    READ_WRITE = 3
};

/**
 * @param AccessMode accessMode Mode to encode
 * @return std::uint8_t Explicit protocol value of that mode
 */
[[nodiscard]] constexpr std::uint8_t accessModeProtocolCode(AccessMode accessMode) noexcept {
    return static_cast<std::uint8_t>(accessMode);
}

/**
 * @param AccessMode accessMode Mode to classify
 * @return bool Whether this access reads content
 */
[[nodiscard]] constexpr bool includesRead(AccessMode accessMode) noexcept {
    return accessMode == AccessMode::READ || accessMode == AccessMode::READ_WRITE;
}

/**
 * @param AccessMode accessMode Mode to classify
 * @return bool Whether this access writes content
 */
[[nodiscard]] constexpr bool includesWrite(AccessMode accessMode) noexcept {
    return accessMode == AccessMode::WRITE || accessMode == AccessMode::READ_WRITE;
}

/**
 * @param std::uint8_t protocolCode Wire value decoded from a request
 * @return std::optional<AccessMode> Matching mode, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<AccessMode> accessModeFromProtocolCode(
    std::uint8_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return AccessMode::READ;
        case 2: return AccessMode::WRITE;
        case 3: return AccessMode::READ_WRITE;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Foundation
