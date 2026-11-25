#pragma once

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one recorder; create and destroy run on the recording thread.
 * Creates the attachment views dynamic rendering needs. The production factory wraps vkCreateImageView
 * and destroys exactly the views it created; tests inject a fake so recording stays device-free.
 */
class RenderingScopeAttachmentFactory {
public:
    virtual ~RenderingScopeAttachmentFactory() = default;

    /**
     * @param VkImage image Attachment image
     * @param VkFormat format View format
     * @param VkImageAspectFlags aspectMask View aspect
     * @param std::uint32_t baseMipLevel First viewed mip
     * @param std::uint32_t mipLevelCount Viewed mip count
     * @param std::uint32_t baseArrayLayer First viewed layer
     * @param std::uint32_t arrayLayerCount Viewed layer count
     * @return std::expected<VkImageView, std::string_view> Created view, or a stable reason
     */
    [[nodiscard]] virtual std::expected<VkImageView, std::string_view> createImageView(
        VkImage image, VkFormat format, VkImageAspectFlags aspectMask,
        std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
        std::uint32_t baseArrayLayer, std::uint32_t arrayLayerCount) = 0;

    /**
     * @param VkImageView imageView View created by this factory
     */
    virtual void destroyImageView(VkImageView imageView) noexcept = 0;
};

} // namespace BarriEww
