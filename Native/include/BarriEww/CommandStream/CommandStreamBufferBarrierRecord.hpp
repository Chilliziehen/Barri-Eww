#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 56-byte buffer memory barrier record (schema v0.1): synchronization2
 *        masks (see CommandStreamGlobalBarrierRecord) plus the buffer slot and byte
 *        range. byteCount of m_wholeByteCount mirrors Vulkan's VK_WHOLE_SIZE ("from
 *        byteOffset to the end of the buffer"). Layout pinned by the static_asserts
 *        below.
 */
struct CommandStreamBufferBarrierRecord {
    /** Sentinel byteCount meaning "from byteOffset to the end of the buffer". */
    static constexpr std::uint64_t m_wholeByteCount = 0xFFFFFFFFFFFFFFFFull;

    std::uint64_t m_sourceStageMask;
    std::uint64_t m_sourceAccessMask;
    std::uint64_t m_destinationStageMask;
    std::uint64_t m_destinationAccessMask;
    std::uint32_t m_bufferSlot;
    std::uint32_t m_reservedFlags;
    std::uint64_t m_byteOffset;
    std::uint64_t m_byteCount;
};

static_assert(sizeof(CommandStreamBufferBarrierRecord) == 56u,
              "Buffer barrier records must be exactly 56 bytes");
static_assert(offsetof(CommandStreamBufferBarrierRecord, m_bufferSlot) == 32u);
static_assert(offsetof(CommandStreamBufferBarrierRecord, m_reservedFlags) == 36u);
static_assert(offsetof(CommandStreamBufferBarrierRecord, m_byteOffset) == 40u);
static_assert(offsetof(CommandStreamBufferBarrierRecord, m_byteCount) == 48u);

} // namespace BarriEww
