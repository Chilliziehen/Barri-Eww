#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Resources {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Backend-neutral usage bits of the 0.2 wire protocol. Declaration order is never a wire value and
 * each constant carries its explicit bit.
 */
enum class ResourceUsage : std::uint64_t {
    SAMPLED = 1ull,
    COLOR_ATTACHMENT = 2ull,
    DEPTH_STENCIL_ATTACHMENT = 4ull,
    STORAGE = 8ull,
    VERTEX = 16ull,
    INDEX = 32ull,
    INDIRECT = 64ull,
    TRANSFER_SOURCE = 128ull,
    TRANSFER_DESTINATION = 256ull,
    UNIFORM = 512ull,
    HOST_WRITE = 1024ull,
    PRESENT = 2048ull,
    DEVICE_ADDRESS = 4096ull,
    HOST_READ = 8192ull
};

/** Union of every defined usage bit. */
inline constexpr std::uint64_t m_all_usage_bits =
    static_cast<std::uint64_t>(ResourceUsage::SAMPLED)
    | static_cast<std::uint64_t>(ResourceUsage::COLOR_ATTACHMENT)
    | static_cast<std::uint64_t>(ResourceUsage::DEPTH_STENCIL_ATTACHMENT)
    | static_cast<std::uint64_t>(ResourceUsage::STORAGE)
    | static_cast<std::uint64_t>(ResourceUsage::VERTEX)
    | static_cast<std::uint64_t>(ResourceUsage::INDEX)
    | static_cast<std::uint64_t>(ResourceUsage::INDIRECT)
    | static_cast<std::uint64_t>(ResourceUsage::TRANSFER_SOURCE)
    | static_cast<std::uint64_t>(ResourceUsage::TRANSFER_DESTINATION)
    | static_cast<std::uint64_t>(ResourceUsage::UNIFORM)
    | static_cast<std::uint64_t>(ResourceUsage::HOST_WRITE)
    | static_cast<std::uint64_t>(ResourceUsage::PRESENT)
    | static_cast<std::uint64_t>(ResourceUsage::DEVICE_ADDRESS)
    | static_cast<std::uint64_t>(ResourceUsage::HOST_READ);

/**
 * @param std::uint64_t usageMask Mask decoded from a request
 * @return bool Whether the mask is non-empty and only carries defined bits
 */
[[nodiscard]] constexpr bool isKnownUsageMask(std::uint64_t usageMask) noexcept {
    return usageMask != 0u && (usageMask & ~m_all_usage_bits) == 0u;
}

/**
 * @param std::uint64_t usageMask Mask decoded from a request
 * @param ResourceUsage usage Bit to test
 * @return bool Whether the mask carries that usage bit
 */
[[nodiscard]] constexpr bool containsUsage(std::uint64_t usageMask,
                                           ResourceUsage usage) noexcept {
    return (usageMask & static_cast<std::uint64_t>(usage)) != 0u;
}

} // namespace BarriEww::Rendering::Resources
