#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 40-byte RenderingTemplateTable directory record (schema v0.1). A template
 *        is the compile-time output for one BeginRendering site (dynamic rendering, no
 *        render passes — ADR-0003 / MC 26.2 baseline): its attachment records live at
 *        attachmentsByteOffset (relative to the table base), the colorAttachmentCount
 *        color records first, then one depth/stencil record when depthAttachmentPresent
 *        is 1. Templates may share attachment regions (deduplication is legitimate).
 *        Layout is the wire format, pinned by the static_asserts below (ADR-0002 D1).
 */
struct CommandStreamRenderingTemplateRecord {
    std::uint32_t m_colorAttachmentCount;
    std::uint32_t m_depthAttachmentPresent;
    std::int32_t m_renderAreaOffsetX;
    std::int32_t m_renderAreaOffsetY;
    std::uint32_t m_renderAreaWidth;
    std::uint32_t m_renderAreaHeight;
    std::uint32_t m_layerCount;
    std::uint32_t m_viewMask;
    std::uint64_t m_attachmentsByteOffset;
};

static_assert(sizeof(CommandStreamRenderingTemplateRecord) == 40u,
              "RenderingTemplateTable directory records must be exactly 40 bytes");
static_assert(offsetof(CommandStreamRenderingTemplateRecord, m_depthAttachmentPresent) == 4u);
static_assert(offsetof(CommandStreamRenderingTemplateRecord, m_renderAreaWidth) == 16u);
static_assert(offsetof(CommandStreamRenderingTemplateRecord, m_layerCount) == 24u);
static_assert(offsetof(CommandStreamRenderingTemplateRecord, m_attachmentsByteOffset) == 32u);

} // namespace BarriEww
