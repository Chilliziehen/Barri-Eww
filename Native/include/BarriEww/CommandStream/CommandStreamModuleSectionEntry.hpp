#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 24-byte BECS module directory entry: which section, its instance index
 *        (the lane index for LaneStream sections, 0 for singleton sections), and the
 *        byte range it occupies within the module. byteOffset is relative to the module
 *        base and must be 8-byte aligned (ADR-0002 D1). Layout is the wire format,
 *        pinned by the static_asserts below.
 */
struct CommandStreamModuleSectionEntry {
    std::uint16_t m_sectionTypeValue;
    std::uint16_t m_reservedFlags;
    std::uint32_t m_sectionIndex;
    std::uint64_t m_byteOffset;
    std::uint64_t m_byteSize;
};

static_assert(sizeof(CommandStreamModuleSectionEntry) == 24u,
              "BECS module directory entries must be exactly 24 bytes");
static_assert(offsetof(CommandStreamModuleSectionEntry, m_reservedFlags) == 2u);
static_assert(offsetof(CommandStreamModuleSectionEntry, m_sectionIndex) == 4u);
static_assert(offsetof(CommandStreamModuleSectionEntry, m_byteOffset) == 8u);
static_assert(offsetof(CommandStreamModuleSectionEntry, m_byteSize) == 16u);

} // namespace BarriEww
