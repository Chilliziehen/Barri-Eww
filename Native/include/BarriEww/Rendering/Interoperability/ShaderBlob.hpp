#pragma once

#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ShaderBlob32 record. Bytes stay in DATA_BYTES at a word-aligned offset.
 */
struct ShaderBlob {
    std::uint64_t m_blob_relative_offset = 0u;
    std::uint64_t m_byte_count = 0u;
    std::uint64_t m_content_version = 0u;
    std::uint32_t m_stage_mask = 0u;

    /**
     * @return bool Whether the offset, size and stage bit are word aligned and defined
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        constexpr std::uint32_t definedStageBits =
            Bindings::m_stage_vertex | Bindings::m_stage_fragment | Bindings::m_stage_compute;
        const bool isSingleStage = m_stage_mask != 0u
            && (m_stage_mask & (m_stage_mask - 1u)) == 0u
            && (m_stage_mask & ~definedStageBits) == 0u;
        return (m_blob_relative_offset & 3u) == 0u && m_byte_count >= 4u
            && (m_byte_count & 3u) == 0u && m_content_version != 0u && isSingleStage;
    }
};

} // namespace BarriEww::Rendering::Interoperability
