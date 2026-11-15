#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 64-byte image barrier record of a barrier batch (schema v0.1):
 *        synchronization2 masks, the image slot, a neutral aspect mask
 *        (CommandStreamImageAspect bits), the neutral layout transition
 *        (CommandStreamImageLayout values) and the subresource range. Counts of
 *        m_remainingCount mirror Vulkan's VK_REMAINING_MIP_LEVELS /
 *        VK_REMAINING_ARRAY_LAYERS. Layout is the wire format, pinned below.
 */
struct CommandStreamImageBarrierRecord {
    /** Count sentinel meaning "all remaining levels/layers from the base". */
    static constexpr std::uint32_t m_remainingCount = 0xFFFFFFFFu;

    std::uint64_t m_sourceStageMask;
    std::uint64_t m_sourceAccessMask;
    std::uint64_t m_destinationStageMask;
    std::uint64_t m_destinationAccessMask;
    std::uint32_t m_imageSlot;
    std::uint32_t m_aspectMaskValue;
    std::uint32_t m_oldLayoutValue;
    std::uint32_t m_newLayoutValue;
    std::uint32_t m_baseMipLevel;
    std::uint32_t m_mipLevelCount;
    std::uint32_t m_baseArrayLayer;
    std::uint32_t m_arrayLayerCount;
};

static_assert(sizeof(CommandStreamImageBarrierRecord) == 64u,
              "Image barrier records must be exactly 64 bytes (schema v0.1)");
static_assert(offsetof(CommandStreamImageBarrierRecord, m_imageSlot) == 32u);
static_assert(offsetof(CommandStreamImageBarrierRecord, m_oldLayoutValue) == 40u);
static_assert(offsetof(CommandStreamImageBarrierRecord, m_baseMipLevel) == 48u);
static_assert(offsetof(CommandStreamImageBarrierRecord, m_arrayLayerCount) == 60u);

} // namespace BarriEww
