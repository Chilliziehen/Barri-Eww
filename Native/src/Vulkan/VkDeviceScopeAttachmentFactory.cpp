#include "BarriEww/Vulkan/VkDeviceScopeAttachmentFactory.hpp"

namespace BarriEww {

std::expected<VkImageView, std::string_view> VkDeviceScopeAttachmentFactory::createImageView(
    VkImage image, VkFormat format, VkImageAspectFlags aspectMask, std::uint32_t baseMipLevel,
    std::uint32_t mipLevelCount, std::uint32_t baseArrayLayer, std::uint32_t arrayLayerCount) {
    if (m_logical_device == VK_NULL_HANDLE) {
        return std::unexpected("scope attachment factory has no device");
    }
    if (image == VK_NULL_HANDLE || format == VK_FORMAT_UNDEFINED || aspectMask == 0u
        || mipLevelCount == 0u || arrayLayerCount == 0u) {
        return std::unexpected("scope attachment view description is incomplete");
    }
    VkImageViewCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    createInfo.image = image;
    createInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
    createInfo.format = format;
    createInfo.subresourceRange.aspectMask = aspectMask;
    createInfo.subresourceRange.baseMipLevel = baseMipLevel;
    createInfo.subresourceRange.levelCount = mipLevelCount;
    createInfo.subresourceRange.baseArrayLayer = baseArrayLayer;
    createInfo.subresourceRange.layerCount = arrayLayerCount;
    VkImageView imageView = VK_NULL_HANDLE;
    if (vkCreateImageView(m_logical_device, &createInfo, nullptr, &imageView) != VK_SUCCESS) {
        return std::unexpected("vkCreateImageView failed for a scope attachment");
    }
    return imageView;
}

void VkDeviceScopeAttachmentFactory::destroyImageView(VkImageView imageView) noexcept {
    if (m_logical_device != VK_NULL_HANDLE && imageView != VK_NULL_HANDLE) {
        vkDestroyImageView(m_logical_device, imageView, nullptr);
    }
}

} // namespace BarriEww
