#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 32-byte rendering attachment record of a rendering template (schema v0.1).
 *        It names an ImageViewHandleTable slot, the neutral layout the attachment is in
 *        during rendering, its load/store operations, and a clear value. The clear value
 *        is four floats for color attachments; for a depth/stencil attachment
 *        clearValue[0] is the depth clear (float) and clearValue[1] reinterprets its
 *        bits as the u32 stencil clear. Layout is the wire format, pinned below.
 */
struct CommandStreamRenderingAttachmentRecord {
    std::uint32_t m_imageViewSlot;
    std::uint32_t m_imageLayoutValue;
    std::uint32_t m_loadOpValue;
    std::uint32_t m_storeOpValue;
    float m_clearValue[4];
};

static_assert(sizeof(CommandStreamRenderingAttachmentRecord) == 32u,
              "Rendering attachment records must be exactly 32 bytes (schema v0.1)");
static_assert(offsetof(CommandStreamRenderingAttachmentRecord, m_imageLayoutValue) == 4u);
static_assert(offsetof(CommandStreamRenderingAttachmentRecord, m_loadOpValue) == 8u);
static_assert(offsetof(CommandStreamRenderingAttachmentRecord, m_storeOpValue) == 12u);
static_assert(offsetof(CommandStreamRenderingAttachmentRecord, m_clearValue) == 16u);

} // namespace BarriEww
