#pragma once

#include <cstddef>
#include <cstdint>

namespace BarriEww {

/**
 * @note ThreadSafety: Plain value type; no internal synchronization.
 * @brief One 40-byte ImageHandleTable entry (schema v0.1). Two mutually exclusive
 *        shapes share the layout (same convention as the buffer table):
 *        - CREATED (importIdentifier == 0): the loader creates the image from the
 *          descriptive fields at load time (device-local, optimal tiling, initial
 *          layout Undefined — first use must transition via an image barrier).
 *        - IMPORTED (importIdentifier != 0): the host binds an existing image (for
 *          example a Minecraft swapchain image) under that identifier at load time;
 *          the provider keeps ownership (§6.3).
 *        Layout is the wire format, pinned by the static_asserts below (ADR-0002 D1).
 */
struct CommandStreamImageHandleTableEntry {
    std::uint32_t m_imageKindValue;
    std::uint32_t m_formatValue;
    std::uint32_t m_width;
    std::uint32_t m_height;
    std::uint32_t m_depth;
    std::uint32_t m_mipLevelCount;
    std::uint32_t m_arrayLayerCount;
    std::uint32_t m_sampleCountValue;
    std::uint32_t m_usageFlags;
    std::uint32_t m_importIdentifier;

    /** Whether this entry is imported rather than loader-created (see struct notes). */
    [[nodiscard]] bool isImported() const noexcept { return m_importIdentifier != 0u; }
};

static_assert(sizeof(CommandStreamImageHandleTableEntry) == 40u,
              "ImageHandleTable entries must be exactly 40 bytes (schema v0.1)");
static_assert(offsetof(CommandStreamImageHandleTableEntry, m_formatValue) == 4u);
static_assert(offsetof(CommandStreamImageHandleTableEntry, m_depth) == 16u);
static_assert(offsetof(CommandStreamImageHandleTableEntry, m_sampleCountValue) == 28u);
static_assert(offsetof(CommandStreamImageHandleTableEntry, m_importIdentifier) == 36u);

} // namespace BarriEww
