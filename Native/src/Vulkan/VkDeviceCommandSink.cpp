#include "BarriEww/Vulkan/VkDeviceCommandSink.hpp"

#include <array>

namespace BarriEww {

void VkDeviceCommandSink::cmdClearDepthStencilImage(
    VkImage image, VkImageLayout imageLayout, float depth, std::uint32_t stencil,
    VkImageAspectFlags aspectMask, std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
    std::uint32_t baseArrayLayer, std::uint32_t arrayLayerCount) noexcept {
    VkClearDepthStencilValue clearValue{};
    clearValue.depth = depth;
    clearValue.stencil = stencil;
    VkImageSubresourceRange subresourceRange{};
    subresourceRange.aspectMask = aspectMask;
    subresourceRange.baseMipLevel = baseMipLevel;
    subresourceRange.levelCount = mipLevelCount;
    subresourceRange.baseArrayLayer = baseArrayLayer;
    subresourceRange.layerCount = arrayLayerCount;
    /* The command overwrites exactly this subresource, so discarding whatever layout and contents
       it had is safe and is the only transition this command needs: a newly allocated image is in
       UNDEFINED and a reused one may be in any layout. */
    VkImageMemoryBarrier transition{};
    transition.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    transition.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    transition.newLayout = imageLayout;
    transition.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.image = image;
    transition.subresourceRange = subresourceRange;
    transition.srcAccessMask = 0u;
    transition.dstAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    vkCmdPipelineBarrier(m_command_buffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                         VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0u, 0u, nullptr, 0u, nullptr, 1u,
                         &transition);
    vkCmdClearDepthStencilImage(m_command_buffer, image, imageLayout, &clearValue, 1u,
                                &subresourceRange);
}

void VkDeviceCommandSink::cmdClearColorImage(VkImage image, VkImageLayout imageLayout,
                                             const float* clearColor,
                                             VkImageAspectFlags aspectMask,
                                             std::uint32_t baseMipLevel,
                                             std::uint32_t mipLevelCount,
                                             std::uint32_t baseArrayLayer,
                                             std::uint32_t arrayLayerCount) noexcept {
    VkClearColorValue clearValue{};
    for (std::uint32_t component = 0u; component < 4u; ++component) {
        clearValue.float32[component] = clearColor[component];
    }
    VkImageSubresourceRange subresourceRange{};
    subresourceRange.aspectMask = aspectMask;
    subresourceRange.baseMipLevel = baseMipLevel;
    subresourceRange.levelCount = mipLevelCount;
    subresourceRange.baseArrayLayer = baseArrayLayer;
    subresourceRange.layerCount = arrayLayerCount;
    /* The clear overwrites the whole subresource, so discarding its previous layout is safe. */
    VkImageMemoryBarrier transition{};
    transition.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    transition.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    transition.newLayout = imageLayout;
    transition.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.image = image;
    transition.subresourceRange = subresourceRange;
    transition.dstAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    vkCmdPipelineBarrier(m_command_buffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                         VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0u, 0u, nullptr, 0u, nullptr, 1u,
                         &transition);
    vkCmdClearColorImage(m_command_buffer, image, imageLayout, &clearValue, 1u,
                         &subresourceRange);
}

void VkDeviceCommandSink::cmdCopyImage(
    VkImage sourceImage, VkImageLayout sourceLayout, VkImage destinationImage,
    VkImageLayout destinationLayout, VkImageAspectFlags aspectMask,
    std::uint32_t sourceMipLevel, std::uint32_t sourceBaseArrayLayer,
    std::uint32_t destinationMipLevel, std::uint32_t destinationBaseArrayLayer,
    std::uint32_t layerCount, VkExtent3D extent) noexcept {
    /* Both images keep their declared layouts outside this command, so each is moved into its
       transfer layout, copied, and moved back. The source keeps its contents; the destination is
       overwritten by the copy. */
    VkImageSubresourceRange sourceRange{};
    sourceRange.aspectMask = aspectMask;
    sourceRange.baseMipLevel = sourceMipLevel;
    sourceRange.levelCount = 1u;
    sourceRange.baseArrayLayer = sourceBaseArrayLayer;
    sourceRange.layerCount = layerCount;
    VkImageSubresourceRange destinationRange{};
    destinationRange.aspectMask = aspectMask;
    destinationRange.baseMipLevel = destinationMipLevel;
    destinationRange.levelCount = 1u;
    destinationRange.baseArrayLayer = destinationBaseArrayLayer;
    destinationRange.layerCount = layerCount;

    VkImageMemoryBarrier toSourceTransfer = {};
    toSourceTransfer.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    toSourceTransfer.srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    toSourceTransfer.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
    toSourceTransfer.oldLayout = sourceLayout;
    toSourceTransfer.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
    toSourceTransfer.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    toSourceTransfer.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    toSourceTransfer.image = sourceImage;
    toSourceTransfer.subresourceRange = sourceRange;

    VkImageMemoryBarrier toDestinationTransfer = {};
    toDestinationTransfer.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    toDestinationTransfer.srcAccessMask = 0u;
    toDestinationTransfer.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
    toDestinationTransfer.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    toDestinationTransfer.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
    toDestinationTransfer.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    toDestinationTransfer.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    toDestinationTransfer.image = destinationImage;
    toDestinationTransfer.subresourceRange = destinationRange;

    const std::array<VkImageMemoryBarrier, 2> transferBarriers{toSourceTransfer,
                                                               toDestinationTransfer};
    vkCmdPipelineBarrier(m_command_buffer, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                         VK_PIPELINE_STAGE_TRANSFER_BIT, 0u, 0u, nullptr, 0u, nullptr,
                         static_cast<std::uint32_t>(transferBarriers.size()),
                         transferBarriers.data());

    VkImageCopy copyRegion{};
    copyRegion.srcSubresource.aspectMask = aspectMask;
    copyRegion.srcSubresource.mipLevel = sourceMipLevel;
    copyRegion.srcSubresource.baseArrayLayer = sourceBaseArrayLayer;
    copyRegion.srcSubresource.layerCount = layerCount;
    copyRegion.dstSubresource.aspectMask = aspectMask;
    copyRegion.dstSubresource.mipLevel = destinationMipLevel;
    copyRegion.dstSubresource.baseArrayLayer = destinationBaseArrayLayer;
    copyRegion.dstSubresource.layerCount = layerCount;
    copyRegion.extent = extent;
    vkCmdCopyImage(m_command_buffer, sourceImage, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                   destinationImage, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1u, &copyRegion);

    VkImageMemoryBarrier toSourceDeclared = toSourceTransfer;
    toSourceDeclared.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
    toSourceDeclared.dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    toSourceDeclared.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
    toSourceDeclared.newLayout = sourceLayout;

    VkImageMemoryBarrier toDestinationDeclared = toDestinationTransfer;
    toDestinationDeclared.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
    toDestinationDeclared.dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    toDestinationDeclared.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
    toDestinationDeclared.newLayout = destinationLayout;

    const std::array<VkImageMemoryBarrier, 2> declaredBarriers{toSourceDeclared,
                                                              toDestinationDeclared};
    vkCmdPipelineBarrier(m_command_buffer, VK_PIPELINE_STAGE_TRANSFER_BIT,
                         VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0u, 0u, nullptr, 0u, nullptr,
                         static_cast<std::uint32_t>(declaredBarriers.size()),
                         declaredBarriers.data());
}

void VkDeviceCommandSink::cmdTransitionImageLayout(
    VkImage image, VkImageLayout oldLayout, VkImageLayout newLayout, VkImageAspectFlags aspectMask,
    std::uint32_t baseMipLevel, std::uint32_t mipLevelCount, std::uint32_t baseArrayLayer,
    std::uint32_t arrayLayerCount) noexcept {
    VkImageMemoryBarrier transition{};
    transition.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    transition.oldLayout = oldLayout;
    transition.newLayout = newLayout;
    transition.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    transition.image = image;
    transition.subresourceRange.aspectMask = aspectMask;
    transition.subresourceRange.baseMipLevel = baseMipLevel;
    transition.subresourceRange.levelCount = mipLevelCount;
    transition.subresourceRange.baseArrayLayer = baseArrayLayer;
    transition.subresourceRange.layerCount = arrayLayerCount;
    transition.srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    transition.dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    vkCmdPipelineBarrier(m_command_buffer, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                         VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0u, 0u, nullptr, 0u, nullptr, 1u,
                         &transition);
}

void VkDeviceCommandSink::cmdBeginRendering(const VkRenderingInfo& renderingInfo) noexcept {
    vkCmdBeginRendering(m_command_buffer, &renderingInfo);
}

void VkDeviceCommandSink::cmdEndRendering() noexcept {
    vkCmdEndRendering(m_command_buffer);
}

void VkDeviceCommandSink::cmdBindGraphicsPipeline(VkPipeline pipeline) noexcept {
    vkCmdBindPipeline(m_command_buffer, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
}

void VkDeviceCommandSink::cmdSetViewport(float x, float y, float width, float height,
                                         float minDepth, float maxDepth) noexcept {
    VkViewport viewport{};
    viewport.x = x;
    viewport.y = y;
    viewport.width = width;
    viewport.height = height;
    viewport.minDepth = minDepth;
    viewport.maxDepth = maxDepth;
    vkCmdSetViewport(m_command_buffer, 0u, 1u, &viewport);
}

void VkDeviceCommandSink::cmdSetScissor(std::int32_t offsetX, std::int32_t offsetY,
                                        std::uint32_t width, std::uint32_t height) noexcept {
    VkRect2D scissor{};
    scissor.offset = VkOffset2D{offsetX, offsetY};
    scissor.extent = VkExtent2D{width, height};
    vkCmdSetScissor(m_command_buffer, 0u, 1u, &scissor);
}

void VkDeviceCommandSink::cmdDraw(std::uint32_t vertexCount, std::uint32_t instanceCount,
                                  std::uint32_t firstVertex,
                                  std::uint32_t firstInstance) noexcept {
    vkCmdDraw(m_command_buffer, vertexCount, instanceCount, firstVertex, firstInstance);
}

void VkDeviceCommandSink::cmdPushConstants(VkPipelineLayout pipelineLayout,
                                           VkShaderStageFlags stageMask, std::uint32_t offset,
                                           std::span<const std::byte> data) noexcept {
    vkCmdPushConstants(m_command_buffer, pipelineLayout, stageMask, offset,
                       static_cast<std::uint32_t>(data.size()), data.data());
}

void VkDeviceCommandSink::cmdBindDescriptorSets(
    VkPipelineBindPoint bindPoint, VkPipelineLayout pipelineLayout, VkDescriptorSet descriptorSet,
    std::uint32_t firstSet, std::span<const std::uint32_t> dynamicOffsets) noexcept {
    vkCmdBindDescriptorSets(m_command_buffer, bindPoint, pipelineLayout, firstSet, 1u,
                            &descriptorSet, static_cast<std::uint32_t>(dynamicOffsets.size()),
                            dynamicOffsets.data());
}

} // namespace BarriEww
