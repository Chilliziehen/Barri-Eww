#pragma once

#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"
#include "BarriEww/Rendering/Foundation/ResourceRange.hpp"
#include "BarriEww/Rendering/Resources/ResourceUploadKind.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ResourceUpload128 record. The bytes stay in the DATA_BYTES section and
 * are addressed by a blob-relative offset; no Java address crosses the boundary.
 */
struct ResourceUpload {
    Foundation::ResourceHandle m_target_handle;
    Foundation::ResourceRange m_target_range;
    Resources::ResourceUploadKind m_upload_kind = Resources::ResourceUploadKind::HOST_WRITE;
    std::uint64_t m_blob_relative_offset = 0u;
    std::uint64_t m_byte_count = 0u;
    std::uint64_t m_row_pitch_bytes = 0u;
    std::uint64_t m_image_pitch_bytes = 0u;
    std::uint64_t m_declared_pass_identifier = 0u;
    std::uint64_t m_upload_identifier = 0u;

    /**
     * @return bool Whether the target, byte range and identities are usable
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (!m_target_handle.isValid() || !m_target_range.isValid()
            || m_byte_count == 0u || m_declared_pass_identifier == 0u
            || m_upload_identifier == 0u) {
            return false;
        }
        if (m_upload_kind == Resources::ResourceUploadKind::BUFFER_IMAGE_COPY) {
            return m_target_range.m_kind == Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES
                && m_row_pitch_bytes != 0u && m_image_pitch_bytes != 0u;
        }
        return m_target_range.m_kind == Foundation::ResourceRangeKind::BUFFER_BYTES
            && m_row_pitch_bytes == 0u && m_image_pitch_bytes == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
