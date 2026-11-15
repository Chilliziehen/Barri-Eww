#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 24-byte BarrierBatchTable directory record (schema v0.1). A batch is the
 *        compile-time barrier pass's output for one ExecuteBarrierBatch site: its
 *        barrier records live at barriersByteOffset (relative to the table base) —
 *        global records first, buffer records after them, image records last. Batches
 *        may share record regions (deduplication is legitimate). Layout is the wire
 *        format, pinned by the static_asserts below (ADR-0002 D1).
 */
struct CommandStreamBarrierBatchRecord {
    std::uint32_t m_globalBarrierCount;
    std::uint32_t m_bufferBarrierCount;
    std::uint32_t m_imageBarrierCount;
    std::uint32_t m_reservedFlags;
    std::uint64_t m_barriersByteOffset;
};

static_assert(sizeof(CommandStreamBarrierBatchRecord) == 24u,
              "BarrierBatchTable directory records must be exactly 24 bytes");
static_assert(offsetof(CommandStreamBarrierBatchRecord, m_imageBarrierCount) == 8u);
static_assert(offsetof(CommandStreamBarrierBatchRecord, m_reservedFlags) == 12u);
static_assert(offsetof(CommandStreamBarrierBatchRecord, m_barriersByteOffset) == 16u);

} // namespace BarriEww
