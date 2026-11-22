#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Resources {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * How one declared upload delivers its bytes to the target range.
 */
enum class ResourceUploadKind : std::uint8_t {
    HOST_WRITE = 1,
    BUFFER_COPY = 2,
    BUFFER_IMAGE_COPY = 3
};

/**
 * @param std::uint32_t protocolCode Wire value decoded from a request
 * @return std::optional<ResourceUploadKind> Matching kind, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<ResourceUploadKind> resourceUploadKindFromProtocolCode(
    std::uint32_t protocolCode) noexcept {
    switch (protocolCode) {
        case 1: return ResourceUploadKind::HOST_WRITE;
        case 2: return ResourceUploadKind::BUFFER_COPY;
        case 3: return ResourceUploadKind::BUFFER_IMAGE_COPY;
        default: return std::nullopt;
    }
}

} // namespace BarriEww::Rendering::Resources
