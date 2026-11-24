#include "BarriEww/Vulkan/VulkanUploadRecorder.hpp"

namespace BarriEww {
namespace {

constexpr std::uint32_t m_undefined_mip_level = 0u;
constexpr std::uint32_t m_single_layer_count = 1u;

VkImageAspectFlags aspectFlagsOf(std::uint32_t neutralAspectMask) noexcept {
    VkImageAspectFlags aspectFlags = 0u;
    if ((neutralAspectMask & 1u) != 0u) {
        aspectFlags |= VK_IMAGE_ASPECT_COLOR_BIT;
    }
    if ((neutralAspectMask & 2u) != 0u) {
        aspectFlags |= VK_IMAGE_ASPECT_DEPTH_BIT;
    }
    if ((neutralAspectMask & 4u) != 0u) {
        aspectFlags |= VK_IMAGE_ASPECT_STENCIL_BIT;
    }
    return aspectFlags;
}

} // namespace

const Rendering::Interoperability::FrameResourceEntry* VulkanUploadRecorder::findEntry(
    std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
    const Rendering::Foundation::ResourceHandle& handle) const noexcept {
    for (const Rendering::Interoperability::FrameResourceEntry& entry : entries) {
        if (entry.m_resource_handle == handle) {
            return &entry;
        }
    }
    return nullptr;
}

std::expected<void, std::string_view> VulkanUploadRecorder::record(
    VkCommandBuffer commandBuffer,
    const Rendering::Interoperability::UploadPlan& uploadPlan,
    std::span<const Rendering::Interoperability::FrameResourceEntry> entries,
    std::span<const std::byte> dataBytes) {
    for (const Rendering::Interoperability::UploadCopyOperation& operation :
         uploadPlan.m_operations) {
        const Rendering::Interoperability::FrameResourceEntry* entry =
            findEntry(entries, operation.m_target_handle);
        if (entry == nullptr) {
            releaseStaging();
            return std::unexpected("upload target is not part of the frame table");
        }
        if (operation.m_blob_relative_offset > dataBytes.size()
            || operation.m_byte_count
                > dataBytes.size() - operation.m_blob_relative_offset) {
            releaseStaging();
            return std::unexpected("upload bytes leave the payload");
        }
        auto staging = m_upload_backend.createStaging(operation.m_byte_count);
        if (!staging.has_value()) {
            releaseStaging();
            return std::unexpected(staging.error());
        }
        m_staging.push_back(staging.value());
        const VulkanStagingAllocation& stagingAllocation = m_staging.back();
        m_upload_backend.writeStaging(
            stagingAllocation, 0u,
            dataBytes.data() + operation.m_blob_relative_offset, operation.m_byte_count);
        m_upload_backend.cmdStagingBarrier(commandBuffer, stagingAllocation.m_buffer);
        if (operation.m_kind == Rendering::Resources::ResourceUploadKind::BUFFER_IMAGE_COPY) {
            const auto imageHandles = m_backing_access.getImage(entry->m_backing_identifier);
            if (!imageHandles.has_value()) {
                releaseStaging();
                return std::unexpected("upload target has no image backing");
            }
            const VkImageAspectFlags aspectFlags =
                aspectFlagsOf(operation.m_target_range.m_aspect_mask);
            if (aspectFlags == 0u) {
                releaseStaging();
                return std::unexpected("upload target image has no usable aspect");
            }
            m_upload_backend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                             VK_IMAGE_LAYOUT_UNDEFINED,
                                             VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, aspectFlags,
                                             operation.m_target_range.m_base_mipmap_level,
                                             operation.m_target_range.m_array_layer_count);
            m_upload_backend.cmdCopyBufferToImage(
                commandBuffer, stagingAllocation.m_buffer, imageHandles->m_image, 0u,
                static_cast<std::uint32_t>(operation.m_row_pitch_bytes),
                operation.m_texel_byte_size,
                static_cast<std::uint32_t>(operation.m_image_height), operation.m_image_width,
                operation.m_image_height, operation.m_target_range.m_base_mipmap_level,
                operation.m_target_range.m_base_array_layer);
            m_upload_backend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                             VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                             VK_IMAGE_LAYOUT_GENERAL, aspectFlags,
                                             operation.m_target_range.m_base_mipmap_level,
                                             operation.m_target_range.m_array_layer_count);
            continue;
        }
        const auto bufferHandles =
            m_backing_access.getBuffer(entry->m_backing_identifier);
        if (!bufferHandles.has_value()) {
            releaseStaging();
            return std::unexpected("upload target has no buffer backing");
        }
        m_upload_backend.cmdCopyBuffer(commandBuffer, stagingAllocation.m_buffer,
                                       bufferHandles->m_buffer, 0u,
                                       operation.m_target_range.m_byte_offset,
                                       operation.m_byte_count);
    }
    (void) m_undefined_mip_level;
    (void) m_single_layer_count;
    return std::expected<void, std::string_view>{};
}

void VulkanUploadRecorder::releaseStaging() noexcept {
    for (const VulkanStagingAllocation& staging : m_staging) {
        m_upload_backend.destroyStaging(staging);
    }
    m_staging.clear();
}

std::size_t VulkanUploadRecorder::getStagingCount() const noexcept {
    return m_staging.size();
}

} // namespace BarriEww
