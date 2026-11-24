#include "BarriEww/Vulkan/VulkanFrameOutputReader.hpp"

#include "BarriEww/Vulkan/VulkanCommandPool.hpp"

#include <cstring>

namespace BarriEww {
namespace {

constexpr std::uint32_t m_depth_aspect_mask = 2u;
constexpr std::uint32_t m_stencil_aspect_mask = 4u;

VkImageLayout sourceLayoutOf(const Rendering::Foundation::ResourceRange& range) noexcept {
    /* A readback output is exported right after the pass that wrote it, so the image still sits in
       the layout that pass used: a colour or depth attachment. The range's aspect selects which. */
    if ((range.m_aspect_mask & (m_depth_aspect_mask | m_stencil_aspect_mask)) != 0u) {
        return VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
    }
    return VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
}

VkImageAspectFlags aspectFlagsOf(std::uint32_t aspectMask) noexcept {
    VkImageAspectFlags flags = 0u;
    if ((aspectMask & 1u) != 0u) {
        flags |= VK_IMAGE_ASPECT_COLOR_BIT;
    }
    if ((aspectMask & m_depth_aspect_mask) != 0u) {
        flags |= VK_IMAGE_ASPECT_DEPTH_BIT;
    }
    if ((aspectMask & m_stencil_aspect_mask) != 0u) {
        flags |= VK_IMAGE_ASPECT_STENCIL_BIT;
    }
    return flags;
}

} // namespace

VulkanFrameOutputReader::VulkanFrameOutputReader(VkDevice logicalDevice,
                                                 const VulkanBackingAccess& backingAccess,
                                                 VulkanCommandBackend& commandBackend,
                                                 VulkanUploadBackend& uploadBackend, VkQueue queue,
                                                 std::uint32_t queueFamilyIndex)
    : m_logical_device(logicalDevice),
      m_backing_access(backingAccess),
      m_command_backend(commandBackend),
      m_upload_backend(uploadBackend),
      m_queue(queue),
      m_queue_family_index(queueFamilyIndex) {
}

std::expected<std::vector<std::byte>, std::string_view> VulkanFrameOutputReader::read(
    const Rendering::Interoperability::FrameResourceTable& table,
    const Rendering::Interoperability::FrameOutputEntry& output, std::uint64_t byteOffset,
    std::uint32_t byteCount, std::uint64_t timeoutNanoseconds) {
    if (m_logical_device == VK_NULL_HANDLE) {
        return std::unexpected("frame output reader has no device");
    }
    if (byteCount == 0u) {
        return std::unexpected("readback byte count must be positive");
    }
    const Rendering::Interoperability::FrameResourceEntry* entry = nullptr;
    for (const Rendering::Interoperability::FrameResourceEntry& candidate : table.getEntries()) {
        if (candidate.m_resource_handle == output.m_resource_handle) {
            entry = &candidate;
            break;
        }
    }
    if (entry == nullptr) {
        return std::unexpected("readback output is not part of the frame table");
    }
    if (output.m_resource_handle.m_resource_kind == Rendering::Foundation::ResourceKind::BUFFER) {
        return readBuffer(output, *entry, byteOffset, byteCount);
    }
    return readImage(output, *entry, byteOffset, byteCount, timeoutNanoseconds);
}

std::expected<std::vector<std::byte>, std::string_view> VulkanFrameOutputReader::readBuffer(
    const Rendering::Interoperability::FrameOutputEntry& output,
    const Rendering::Interoperability::FrameResourceEntry& entry, std::uint64_t byteOffset,
    std::uint32_t byteCount) {
    (void) output;
    const std::optional<VulkanBufferHandles> bufferHandles =
        m_backing_access.getBuffer(entry.m_backing_identifier);
    if (!bufferHandles.has_value()) {
        return std::unexpected("readback output has no buffer backing");
    }
    if (byteOffset > bufferHandles->m_byte_size
        || byteCount > bufferHandles->m_byte_size - byteOffset) {
        return std::unexpected("readback window leaves the output backing");
    }
    void* mappedBytes = nullptr;
    if (vkMapMemory(m_logical_device, bufferHandles->m_memory, 0u, bufferHandles->m_byte_size, 0u,
                    &mappedBytes)
            != VK_SUCCESS
        || mappedBytes == nullptr) {
        return std::unexpected("readback output memory is not host visible");
    }
    VkMappedMemoryRange mappedRange{};
    mappedRange.sType = VK_STRUCTURE_TYPE_MAPPED_MEMORY_RANGE;
    mappedRange.memory = bufferHandles->m_memory;
    mappedRange.offset = 0u;
    mappedRange.size = VK_WHOLE_SIZE;
    (void) vkInvalidateMappedMemoryRanges(m_logical_device, 1u, &mappedRange);
    std::vector<std::byte> readbackBytes(byteCount);
    std::memcpy(readbackBytes.data(), static_cast<const std::byte*>(mappedBytes) + byteOffset,
                byteCount);
    vkUnmapMemory(m_logical_device, bufferHandles->m_memory);
    return readbackBytes;
}

std::expected<std::vector<std::byte>, std::string_view> VulkanFrameOutputReader::readImage(
    const Rendering::Interoperability::FrameOutputEntry& output,
    const Rendering::Interoperability::FrameResourceEntry& entry, std::uint64_t byteOffset,
    std::uint32_t byteCount, std::uint64_t timeoutNanoseconds) {
    if (output.m_width == 0u || output.m_height == 0u || output.m_texel_byte_size == 0u) {
        return std::unexpected("readback output has no image extent");
    }
    const std::uint64_t imageByteCount = static_cast<std::uint64_t>(output.m_width)
        * output.m_height * output.m_texel_byte_size;
    if (byteOffset > imageByteCount || byteCount > imageByteCount - byteOffset) {
        return std::unexpected("readback window leaves the exported image");
    }
    const std::optional<VulkanImageHandles> imageHandles =
        m_backing_access.getImage(entry.m_backing_identifier);
    if (!imageHandles.has_value()) {
        return std::unexpected("readback output has no image backing");
    }
    const VkImageAspectFlags aspectFlags = aspectFlagsOf(output.m_resource_range.m_aspect_mask);
    if (aspectFlags == 0u) {
        return std::unexpected("readback output range has no usable aspect");
    }
    const auto staging = m_upload_backend.createStaging(imageByteCount);
    if (!staging.has_value()) {
        return std::unexpected(staging.error());
    }
    const VulkanStagingAllocation stagingAllocation = staging.value();
    const VkImageLayout sourceLayout = sourceLayoutOf(output.m_resource_range);
    BarriEww::VulkanCommandPool commandPool(m_command_backend, m_queue_family_index, m_queue);
    const auto executed = commandPool.execute(
        [&](VkCommandBuffer commandBuffer) -> std::expected<void, std::string_view> {
            m_upload_backend.cmdImageBarrier(commandBuffer, imageHandles->m_image, sourceLayout,
                                             VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, aspectFlags,
                                             0u, 1u);
            VkBufferImageCopy copyRegion{};
            copyRegion.bufferOffset = 0u;
            copyRegion.imageSubresource.aspectMask = aspectFlags;
            copyRegion.imageSubresource.mipLevel =
                output.m_resource_range.m_base_mipmap_level;
            copyRegion.imageSubresource.baseArrayLayer =
                output.m_resource_range.m_base_array_layer;
            copyRegion.imageSubresource.layerCount =
                output.m_resource_range.m_array_layer_count == 0u
                ? 1u
                : output.m_resource_range.m_array_layer_count;
            copyRegion.imageExtent.width = output.m_width;
            copyRegion.imageExtent.height = output.m_height;
            copyRegion.imageExtent.depth = 1u;
            vkCmdCopyImageToBuffer(commandBuffer, imageHandles->m_image,
                                   VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                                   stagingAllocation.m_buffer, 1u, &copyRegion);
            m_upload_backend.cmdImageBarrier(commandBuffer, imageHandles->m_image,
                                             VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, sourceLayout,
                                             aspectFlags, 0u, 1u);
            return std::expected<void, std::string_view>{};
        },
        timeoutNanoseconds);
    if (!executed.has_value()) {
        m_upload_backend.destroyStaging(stagingAllocation);
        return std::unexpected(executed.error());
    }
    std::vector<std::byte> readbackBytes(byteCount);
    if (stagingAllocation.m_mapped == nullptr) {
        m_upload_backend.destroyStaging(stagingAllocation);
        return std::unexpected("readback staging allocation is not mapped");
    }
    std::memcpy(readbackBytes.data(),
                static_cast<const std::byte*>(stagingAllocation.m_mapped) + byteOffset,
                byteCount);
    m_upload_backend.destroyStaging(stagingAllocation);
    return readbackBytes;
}

} // namespace BarriEww
