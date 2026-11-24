#include "BarriEww/Rendering/Interoperability/UploadPlan.hpp"

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"

#include <cstddef>

namespace BarriEww::Rendering::Interoperability {
namespace {

const ResourceRequestDescription* findRequest(const RenderingResourceSections& resources,
                                              const Foundation::ResourceHandle& handle) noexcept {
    for (const ResourceRequestDescription& request : resources.m_requests) {
        if (request.m_resource_handle == handle) {
            return &request;
        }
    }
    return nullptr;
}

std::uint32_t mipDimension(std::uint32_t dimension, std::uint32_t level) noexcept {
    const std::uint32_t shifted = level >= 32u ? 0u : dimension >> level;
    return shifted == 0u ? 1u : shifted;
}

} // namespace

std::expected<UploadPlan, std::string_view> buildUploadPlan(
    const RenderingResourceSections& resources) noexcept {
    UploadPlan uploadPlan;
    uploadPlan.m_operations.reserve(resources.m_uploads.size());
    for (const ResourceUpload& upload : resources.m_uploads) {
        const ResourceRequestDescription* request = findRequest(resources, upload.m_target_handle);
        if (request == nullptr) {
            return std::unexpected("upload target is not a requested resource");
        }
        if (upload.m_blob_relative_offset > resources.m_data_bytes.size()
            || upload.m_byte_count
                > resources.m_data_bytes.size() - upload.m_blob_relative_offset) {
            return std::unexpected("upload bytes leave the data section");
        }
        const bool isImage =
            request->m_resource_handle.m_resource_kind == Foundation::ResourceKind::IMAGE;
        const bool isBuffer = request->m_resource_handle.m_resource_kind
            == Foundation::ResourceKind::BUFFER;
        std::uint32_t imageWidth = 0u;
        std::uint32_t imageHeight = 0u;
        std::uint32_t imageDepth = 0u;
        std::uint32_t texelByteSize = 0u;
        if (upload.m_upload_kind == Resources::ResourceUploadKind::BUFFER_IMAGE_COPY) {
            if (!isImage) {
                return std::unexpected("buffer-to-image upload needs an image target");
            }
            const ImageDescription& description = resources.m_image_descriptions[
                static_cast<std::size_t>(request->m_description_index)];
            const auto imageFormat = static_cast<CommandStreamImageFormat>(description.m_format);
            texelByteSize = commandStreamImageFormatTexelByteSize(imageFormat);
            if (texelByteSize == 0u) {
                return std::unexpected("upload target format has no texel size");
            }
            const std::uint32_t mipWidth = mipDimension(description.m_width,
                upload.m_target_range.m_base_mipmap_level);
            const std::uint32_t mipHeight = mipDimension(description.m_height,
                upload.m_target_range.m_base_mipmap_level);
            imageWidth = mipWidth;
            imageHeight = mipHeight;
            imageDepth = mipDimension(description.m_depth,
                upload.m_target_range.m_base_mipmap_level);
            const std::uint64_t minimumRowPitch =
                static_cast<std::uint64_t>(mipWidth) * texelByteSize;
            if (upload.m_row_pitch_bytes < minimumRowPitch
                || upload.m_image_pitch_bytes < upload.m_row_pitch_bytes * mipHeight
                || upload.m_byte_count < upload.m_image_pitch_bytes) {
                return std::unexpected("image upload pitches do not cover the mip level");
            }
            if (upload.m_row_pitch_bytes % texelByteSize != 0u) {
                /* Vulkan states the row stride in texels, so a pitch that is not a whole number
                   of texels cannot be expressed and must be rejected instead of rounded. */
                return std::unexpected("image upload row pitch is not a texel multiple");
            }
        } else {
            if (!isBuffer) {
                return std::unexpected("host or buffer copies need a buffer target");
            }
            if (upload.m_byte_count != upload.m_target_range.m_byte_length) {
                return std::unexpected("upload byte count differs from its declared range");
            }
        }
        UploadCopyOperation operation;
        operation.m_upload_identifier = upload.m_upload_identifier;
        operation.m_target_handle = upload.m_target_handle;
        operation.m_target_range = upload.m_target_range;
        operation.m_kind = upload.m_upload_kind;
        operation.m_blob_relative_offset = upload.m_blob_relative_offset;
        operation.m_byte_count = upload.m_byte_count;
        operation.m_row_pitch_bytes = upload.m_row_pitch_bytes;
        operation.m_image_pitch_bytes = upload.m_image_pitch_bytes;
        operation.m_declared_pass_identifier = upload.m_declared_pass_identifier;
        operation.m_image_width = imageWidth;
        operation.m_image_height = imageHeight;
        operation.m_image_depth = imageDepth;
        operation.m_texel_byte_size = texelByteSize;
        uploadPlan.m_operations.push_back(operation);
    }
    return uploadPlan;
}

} // namespace BarriEww::Rendering::Interoperability
