#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Logical resource kinds addressable by the render graph. Values are explicit protocol codes and
 * never derive from declaration order; acceleration structures receive their own kind later.
 */
enum class ResourceKind : std::uint8_t {
    IMAGE = 1,
    BUFFER = 2,
    MATERIAL = 3,
    MESH = 4
};

/**
 * @param ResourceKind resourceKind Kind to encode
 * @return std::uint8_t Explicit protocol value of that kind
 */
[[nodiscard]] constexpr std::uint8_t resourceKindProtocolCode(ResourceKind resourceKind) noexcept {
    return static_cast<std::uint8_t>(resourceKind);
}

/**
 * @param std::uint8_t protocolCode Wire value decoded from a request
 * @return std::optional<ResourceKind> Matching kind, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ResourceKind> resourceKindFromProtocolCode(
    std::uint8_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ResourceKind::IMAGE;
        case 2: return ResourceKind::BUFFER;
        case 3: return ResourceKind::MATERIAL;
        case 4: return ResourceKind::MESH;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Foundation
