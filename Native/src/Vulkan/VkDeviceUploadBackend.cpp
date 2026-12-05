#include "BarriEww/Vulkan/VkDeviceUploadBackend.hpp"

#include <cstring>

namespace BarriEww {

VkDeviceUploadBackend::VkDeviceUploadBackend(VkPhysicalDevice physicalDevice,
                                             VkDevice logicalDevice)
    : m_physical_device(physicalDevice), m_logical_device(logicalDevice) {
    vkGetPhysicalDeviceMemoryProperties(m_physical_device, &m_memory_properties);
}

std::expected<VulkanStagingAllocation, std::string_view>
VkDeviceUploadBackend::createStaging(std::uint64_t byteSize) {
    if (byteSize == 0u) {
        return std::unexpected("staging byte size must be positive");
    }
    VkBufferCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    createInfo.size = byteSize;
    /* A staging buffer is the source of an upload and the destination of a readback. */
    createInfo.usage = VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    createInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    VkBuffer buffer = VK_NULL_HANDLE;
    if (vkCreateBuffer(m_logical_device, &createInfo, nullptr, &buffer) != VK_SUCCESS
        || buffer == VK_NULL_HANDLE) {
        return std::unexpected("vkCreateBuffer failed for staging");
    }
    VkMemoryRequirements requirements{};
    vkGetBufferMemoryRequirements(m_logical_device, buffer, &requirements);
    const std::optional<VkMemoryPropertyFlags> requiredProperties =
        bufferMemoryProperties(2u);
    const std::optional<std::uint32_t> memoryTypeIndex = selectMemoryTypeIndex(
        m_memory_properties, requirements.memoryTypeBits, requiredProperties.value());
    if (!memoryTypeIndex.has_value()) {
        vkDestroyBuffer(m_logical_device, buffer, nullptr);
        return std::unexpected("no host-visible memory type for staging");
    }
    VkMemoryAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocateInfo.allocationSize = requirements.size;
    allocateInfo.memoryTypeIndex = memoryTypeIndex.value();
    VkDeviceMemory memory = VK_NULL_HANDLE;
    if (vkAllocateMemory(m_logical_device, &allocateInfo, nullptr, &memory) != VK_SUCCESS
        || memory == VK_NULL_HANDLE) {
        vkDestroyBuffer(m_logical_device, buffer, nullptr);
        return std::unexpected("vkAllocateMemory failed for staging");
    }
    if (vkBindBufferMemory(m_logical_device, buffer, memory, 0u) != VK_SUCCESS) {
        vkFreeMemory(m_logical_device, memory, nullptr);
        vkDestroyBuffer(m_logical_device, buffer, nullptr);
        return std::unexpected("vkBindBufferMemory failed for staging");
    }
    void* mapped = nullptr;
    if (vkMapMemory(m_logical_device, memory, 0u, VK_WHOLE_SIZE, 0u, &mapped) != VK_SUCCESS) {
        vkFreeMemory(m_logical_device, memory, nullptr);
        vkDestroyBuffer(m_logical_device, buffer, nullptr);
        return std::unexpected("vkMapMemory failed for staging");
    }
    VulkanStagingAllocation staging;
    staging.m_buffer = buffer;
    staging.m_memory = memory;
    staging.m_mapped = mapped;
    staging.m_byte_size = byteSize;
    return staging;
}

void VkDeviceUploadBackend::writeStaging(const VulkanStagingAllocation& staging,
                                         std::uint64_t byteOffset, const void* sourceBytes,
                                         std::uint64_t byteCount) noexcept {
    if (staging.m_mapped == nullptr
        || byteOffset + byteCount > staging.m_byte_size) {
        return;
    }
    std::memcpy(static_cast<std::byte*>(staging.m_mapped) + byteOffset, sourceBytes,
                static_cast<std::size_t>(byteCount));
}

void VkDeviceUploadBackend::destroyStaging(
    const VulkanStagingAllocation& staging) noexcept {
    if (staging.m_memory != VK_NULL_HANDLE) {
        vkUnmapMemory(m_logical_device, staging.m_memory);
        vkFreeMemory(m_logical_device, staging.m_memory, nullptr);
    }
    if (staging.m_buffer != VK_NULL_HANDLE) {
        vkDestroyBuffer(m_logical_device, staging.m_buffer, nullptr);
    }
}

void VkDeviceUploadBackend::cmdStagingBarrier(VkCommandBuffer commandBuffer,
                                              VkBuffer stagingBuffer) noexcept {
    VkBufferMemoryBarrier barrier{};
    barrier.sType = VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
    barrier.srcAccessMask = VK_ACCESS_HOST_WRITE_BIT;
    barrier.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
    barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.buffer = stagingBuffer;
    barrier.offset = 0u;
    barrier.size = VK_WHOLE_SIZE;
    vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_HOST_BIT,
                         VK_PIPELINE_STAGE_TRANSFER_BIT, 0u, 0u, nullptr, 1u, &barrier, 0u,
                         nullptr);
}

void VkDeviceUploadBackend::cmdCopyBuffer(VkCommandBuffer commandBuffer, VkBuffer source,
                                          VkBuffer destination, std::uint64_t sourceOffset,
                                          std::uint64_t destinationOffset,
                                          std::uint64_t byteCount) noexcept {
    VkBufferCopy copyRegion{};
    copyRegion.srcOffset = sourceOffset;
    copyRegion.dstOffset = destinationOffset;
    copyRegion.size = byteCount;
    vkCmdCopyBuffer(commandBuffer, source, destination, 1u, &copyRegion);
}

void VkDeviceUploadBackend::cmdCopyBufferToImage(
    VkCommandBuffer commandBuffer, VkBuffer source, VkImage destination,
    std::uint64_t sourceOffset, std::uint32_t rowPitchBytes, std::uint32_t texelByteSize,
    std::uint32_t imageHeight, std::uint32_t width, std::uint32_t height,
    std::uint32_t mipLevel, std::uint32_t arrayLayer) noexcept {
    VkBufferImageCopy copyRegion{};
    copyRegion.bufferOffset = sourceOffset;
    /* Vulkan expresses the row stride in texels, not bytes; zero means tightly packed. The plan
       guarantees rowPitchBytes is a whole number of texels, so the division is exact. */
    copyRegion.bufferRowLength =
        (texelByteSize != 0u && rowPitchBytes % texelByteSize == 0u)
            ? rowPitchBytes / texelByteSize
            : 0u;
    copyRegion.bufferImageHeight = 0u;
    copyRegion.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    copyRegion.imageSubresource.mipLevel = mipLevel;
    copyRegion.imageSubresource.baseArrayLayer = arrayLayer;
    copyRegion.imageSubresource.layerCount = 1u;
    copyRegion.imageExtent.width = width;
    copyRegion.imageExtent.height = height;
    copyRegion.imageExtent.depth = 1u;
    (void) imageHeight;
    vkCmdCopyBufferToImage(commandBuffer, source, destination,
                           VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1u, &copyRegion);
}

void VkDeviceUploadBackend::cmdImageBarrier(VkCommandBuffer commandBuffer, VkImage image,
                                            VkImageLayout oldLayout, VkImageLayout newLayout,
                                            std::uint32_t aspectMask, std::uint32_t mipLevel,
                                            std::uint32_t layerCount) noexcept {
    VkImageMemoryBarrier barrier{};
    barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    barrier.oldLayout = oldLayout;
    barrier.newLayout = newLayout;
    barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.image = image;
    barrier.subresourceRange.aspectMask = aspectMask;
    barrier.subresourceRange.baseMipLevel = mipLevel;
    barrier.subresourceRange.levelCount = 1u;
    barrier.subresourceRange.baseArrayLayer = 0u;
    barrier.subresourceRange.layerCount = layerCount;
    const bool isTransferDestination = newLayout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
    barrier.srcAccessMask = isTransferDestination ? 0u : VK_ACCESS_TRANSFER_WRITE_BIT;
    barrier.dstAccessMask =
        isTransferDestination ? VK_ACCESS_TRANSFER_WRITE_BIT : VK_ACCESS_SHADER_READ_BIT;
    vkCmdPipelineBarrier(commandBuffer,
                         isTransferDestination ? VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT
                                               : VK_PIPELINE_STAGE_TRANSFER_BIT,
                         isTransferDestination ? VK_PIPELINE_STAGE_TRANSFER_BIT
                                               : VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                         0u, 0u, nullptr, 0u, nullptr, 1u, &barrier);
}

} // namespace BarriEww
