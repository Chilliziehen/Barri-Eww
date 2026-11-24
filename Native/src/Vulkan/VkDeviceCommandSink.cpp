#include "BarriEww/Vulkan/VkDeviceCommandSink.hpp"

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
    vkCmdClearDepthStencilImage(m_command_buffer, image, imageLayout, &clearValue, 1u,
                                &subresourceRange);
}

void VkDeviceCommandSink::cmdPushConstants(VkPipelineLayout pipelineLayout,
                                           VkShaderStageFlags stageMask, std::uint32_t offset,
                                           std::span<const std::byte> data) noexcept {
    vkCmdPushConstants(m_command_buffer, pipelineLayout, stageMask, offset,
                       static_cast<std::uint32_t>(data.size()), data.data());
}

void VkDeviceCommandSink::cmdBindDescriptorSets(
    VkPipelineBindPoint bindPoint, VkDescriptorSet descriptorSet, std::uint32_t firstSet,
    std::span<const std::uint32_t> dynamicOffsets) noexcept {
    vkCmdBindDescriptorSets(m_command_buffer, bindPoint, VK_NULL_HANDLE, firstSet, 1u,
                            &descriptorSet, static_cast<std::uint32_t>(dynamicOffsets.size()),
                            dynamicOffsets.data());
}

} // namespace BarriEww
