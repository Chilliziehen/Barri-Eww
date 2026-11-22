#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Resources {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical retention policy of one resource. Values are explicit protocol codes.
 */
enum class ResourceOwnership : std::uint8_t {
    TRANSIENT = 1,
    ASSET = 2,
    PERSISTENT = 3,
    BORROWED = 4
};

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<ResourceOwnership> Matching ownership, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ResourceOwnership> resourceOwnershipFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ResourceOwnership::TRANSIENT;
        case 2: return ResourceOwnership::ASSET;
        case 3: return ResourceOwnership::PERSISTENT;
        case 4: return ResourceOwnership::BORROWED;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Resources
