#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Stable category of a rendering failure. Values are explicit protocol codes; CANCELLED and
 * DEVICE_LOST stay distinct.
 */
enum class RenderingErrorCode : std::uint8_t {
    INVALID_ARGUMENT = 1,
    STALE_HANDLE = 2,
    TYPE_MISMATCH = 3,
    INVALID_RANGE = 4,
    UNDECLARED_ACCESS = 5,
    UNINITIALIZED_READ = 6,
    DEPENDENCY_CYCLE = 7,
    UNSUPPORTED_CAPABILITY = 8,
    BUDGET_EXCEEDED = 9,
    ALLOCATION_FAILED = 10,
    PIPELINE_FAILED = 11,
    RECORDING_FAILED = 12,
    SUBMISSION_FAILED = 13,
    PRESENTATION_FAILED = 14,
    DEVICE_LOST = 15,
    CANCELLED = 16,
    INTERNAL_FAILURE = 17,
    NOT_READY = 18
};

/**
 * @param RenderingErrorCode errorCode Category to encode
 * @return std::uint8_t Explicit protocol value of that category
 */
[[nodiscard]] constexpr std::uint8_t renderingErrorProtocolCode(
    RenderingErrorCode errorCode) noexcept {
    return static_cast<std::uint8_t>(errorCode);
}

/**
 * @param RenderingErrorCode errorCode Category to classify
 * @return bool Whether a declared fallback may retry before submission
 */
[[nodiscard]] constexpr bool isRetryableBeforeSubmission(RenderingErrorCode errorCode) noexcept {
    return errorCode == RenderingErrorCode::BUDGET_EXCEEDED
        || errorCode == RenderingErrorCode::ALLOCATION_FAILED
        || errorCode == RenderingErrorCode::PIPELINE_FAILED;
}

/**
 * @param std::uint8_t protocolCode Wire value decoded from a boundary status
 * @return std::optional<RenderingErrorCode> Matching category, or nullopt when unknown
 */
[[nodiscard]] constexpr std::optional<RenderingErrorCode> renderingErrorCodeFromProtocolCode(
    std::uint8_t protocolCode) noexcept {
    if (protocolCode < 1u || protocolCode > 18u) {
        return std::nullopt;
    }
    return static_cast<RenderingErrorCode>(protocolCode);
}

} // namespace BarriEww::Rendering::Foundation
