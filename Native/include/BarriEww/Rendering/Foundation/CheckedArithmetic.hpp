#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

namespace BarriEww::Rendering::Foundation {

/** Error text returned by the checked arithmetic helpers. */
using CheckedArithmeticError = std::string_view;

/**
 * @param std::uint64_t leftByteCount First byte count
 * @param std::uint64_t rightByteCount Second byte count
 * @return std::expected<std::uint64_t, CheckedArithmeticError> Sum, or an overflow description
 */
[[nodiscard]] constexpr std::expected<std::uint64_t, CheckedArithmeticError> addByteCounts(
    std::uint64_t leftByteCount, std::uint64_t rightByteCount) noexcept {
    if (leftByteCount > UINT64_MAX - rightByteCount) {
        return std::unexpected("byte count addition overflow");
    }
    return leftByteCount + rightByteCount;
}

/**
 * @param std::uint64_t elementCount Element count
 * @param std::uint64_t elementByteSize Size of one element
 * @return std::expected<std::uint64_t, CheckedArithmeticError> Product, or an overflow description
 */
[[nodiscard]] constexpr std::expected<std::uint64_t, CheckedArithmeticError> multiplyByteCount(
    std::uint64_t elementCount, std::uint64_t elementByteSize) noexcept {
    if (elementCount != 0u && elementByteSize > UINT64_MAX / elementCount) {
        return std::unexpected("byte count multiplication overflow");
    }
    return elementCount * elementByteSize;
}

/**
 * @param std::uint64_t byteOffset Offset to align
 * @param std::uint64_t byteAlignment Positive power-of-two alignment
 * @return std::expected<std::uint64_t, CheckedArithmeticError> Aligned offset, or a rejection
 */
[[nodiscard]] constexpr std::expected<std::uint64_t, CheckedArithmeticError> alignByteOffset(
    std::uint64_t byteOffset, std::uint64_t byteAlignment) noexcept {
    if (byteAlignment == 0u || (byteAlignment & (byteAlignment - 1u)) != 0u) {
        return std::unexpected("byte alignment must be a positive power of two");
    }
    const std::uint64_t paddedOffset = byteOffset + (byteAlignment - 1u);
    if (paddedOffset < byteOffset) {
        return std::unexpected("alignment overflow");
    }
    return paddedOffset & ~(byteAlignment - 1u);
}

/**
 * @param std::uint64_t capacityByteCount Capacity of the containing allocation
 * @param std::uint64_t byteOffset Offset inside that allocation
 * @param std::uint64_t byteCount Byte count of the range
 * @return std::expected<void, CheckedArithmeticError> Success, or a rejection
 */
[[nodiscard]] constexpr std::expected<void, CheckedArithmeticError> requireContainedRange(
    std::uint64_t capacityByteCount, std::uint64_t byteOffset,
    std::uint64_t byteCount) noexcept {
    if (byteOffset > capacityByteCount || byteCount > capacityByteCount - byteOffset) {
        return std::unexpected("range leaves its allocation");
    }
    return {};
}

/**
 * @param std::uint64_t count Count to narrow
 * @return std::expected<std::uint32_t, CheckedArithmeticError> Narrowed count, or a rejection
 */
[[nodiscard]] constexpr std::expected<std::uint32_t, CheckedArithmeticError>
requireUint32Count(std::uint64_t count) noexcept {
    if (count > UINT32_MAX) {
        return std::unexpected("count exceeds 32-bit range");
    }
    return static_cast<std::uint32_t>(count);
}

} // namespace BarriEww::Rendering::Foundation
