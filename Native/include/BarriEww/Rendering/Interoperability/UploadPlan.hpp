#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRequestDecoder.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One copy the uploader must perform before recording: it names the logical target, the range and
 * the owned blob bytes, never a backend handle and never a Java address.
 */
struct UploadCopyOperation {
    std::uint64_t m_upload_identifier = 0u;
    Foundation::ResourceHandle m_target_handle;
    Foundation::ResourceRange m_target_range;
    Resources::ResourceUploadKind m_kind = Resources::ResourceUploadKind::HOST_WRITE;
    std::uint64_t m_blob_relative_offset = 0u;
    std::uint64_t m_byte_count = 0u;
    std::uint64_t m_row_pitch_bytes = 0u;
    std::uint64_t m_image_pitch_bytes = 0u;
    std::uint64_t m_declared_pass_identifier = 0u;
    std::uint32_t m_image_width = 0u;
    std::uint32_t m_image_height = 0u;
    std::uint32_t m_image_depth = 0u;
    std::uint32_t m_texel_byte_size = 0u;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Deterministic upload plan in request order. The recorder consumes it inside the declared
 * producer pass; the plan never issues work by itself.
 */
struct UploadPlan {
    std::vector<UploadCopyOperation> m_operations;
};

/**
 * @note ThreadSafety: Pure function over immutable records.
 * Turns validated RESOURCE_UPLOADS into ordered copy operations and checks every byte count and
 * pitch against the described target: buffer copies must match their range exactly, image copies
 * must provide a row pitch that covers one mip row and an image pitch that covers the mip.
 *
 * @param RenderingResourceSections resources Validated resource sections
 * @return std::expected<UploadPlan, std::string_view> Plan, or a stable reason
 */
[[nodiscard]] std::expected<UploadPlan, std::string_view> buildUploadPlan(
    const RenderingResourceSections& resources) noexcept;

} // namespace BarriEww::Rendering::Interoperability
