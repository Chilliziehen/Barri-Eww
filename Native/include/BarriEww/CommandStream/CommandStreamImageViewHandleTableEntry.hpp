#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 32-byte ImageViewHandleTable entry (schema v0.1). The entry describes a
 *        static non-array view of an ImageHandleTable source slot. It is pure BECS data:
 *        source-slot existence and backend compatibility are verified when native
 *        materialization joins both tables. Layout is the wire format, pinned by the
 *        static_asserts below (ADR-0002 D1).
 */
struct CommandStreamImageViewHandleTableEntry {
    /** Count sentinel meaning "all remaining mip levels/array layers from the base"
     *  (mirrors Vulkan's VK_REMAINING_*); a view must resolve mip counts explicitly, so
     *  the validator rejects this value for mipLevelCount. */
    static constexpr std::uint32_t m_remainingCount = 0xFFFFFFFFu;

    std::uint32_t m_imageSlot;
    std::uint32_t m_imageViewKindValue;
    std::uint32_t m_formatValue;
    std::uint32_t m_aspectMaskValue;
    std::uint32_t m_baseMipLevel;
    std::uint32_t m_mipLevelCount;
    std::uint32_t m_baseArrayLayer;
    std::uint32_t m_arrayLayerCount;
};

static_assert(sizeof(CommandStreamImageViewHandleTableEntry) == 32u,
              "ImageViewHandleTable entries must be exactly 32 bytes (schema v0.1)");
static_assert(offsetof(CommandStreamImageViewHandleTableEntry, m_imageViewKindValue) == 4u);
static_assert(offsetof(CommandStreamImageViewHandleTableEntry, m_aspectMaskValue) == 12u);
static_assert(offsetof(CommandStreamImageViewHandleTableEntry, m_mipLevelCount) == 20u);
static_assert(offsetof(CommandStreamImageViewHandleTableEntry, m_arrayLayerCount) == 28u);

} // namespace BarriEww
