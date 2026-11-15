#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief The 32-byte BECS lane-stream header (ADR-0002 D3). The layout below is the
 *        wire format itself: field order, sizes and natural alignment match the byte
 *        layout written by the Java side (little-endian, ADR-0002 D1), which the
 *        static_asserts at the bottom pin down at compile time (T0[1]).
 */
struct CommandStreamHeader {
    /** Expected magic bytes "BECS" identifying a lane stream. */
    static constexpr std::uint8_t m_expectedMagicBytes[4] = {0x42u, 0x45u, 0x43u, 0x53u};
    /** Current format major version; replayers accept exactly this major (ADR-0002 D6). */
    static constexpr std::uint16_t m_currentVersionMajor = 0u;
    /** Current format minor version; minors are additive, streams newer than this are rejected. */
    static constexpr std::uint16_t m_currentVersionMinor = 1u;
    /** Required alignment of every command and of the stream base address. */
    static constexpr std::size_t m_commandAlignment = 8u;

    std::uint8_t m_magicBytes[4];
    std::uint16_t m_versionMajor;
    std::uint16_t m_versionMinor;
    std::uint32_t m_laneIndex;
    std::uint32_t m_commandCount;
    std::uint64_t m_totalByteSize;
    std::uint64_t m_graphHash;
};

static_assert(sizeof(CommandStreamHeader) == 32u,
              "BECS lane-stream header must be exactly 32 bytes (ADR-0002 D3)");
static_assert(offsetof(CommandStreamHeader, m_versionMajor) == 4u);
static_assert(offsetof(CommandStreamHeader, m_versionMinor) == 6u);
static_assert(offsetof(CommandStreamHeader, m_laneIndex) == 8u);
static_assert(offsetof(CommandStreamHeader, m_commandCount) == 12u);
static_assert(offsetof(CommandStreamHeader, m_totalByteSize) == 16u);
static_assert(offsetof(CommandStreamHeader, m_graphHash) == 24u);

} // namespace BarriEww
