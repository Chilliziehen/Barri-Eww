#pragma once

#include "BarriEww/Vulkan/RenderingScopeAttachmentFactory.hpp"

#include <cstdint>
#include <expected>
#include <string_view>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Owned by one recorder; create and destroy run on the recording thread.
 * Production attachment factory: one 2D view per attachment, destroyed by the recorder when the
 * render instance ends.
 */
class VkDeviceScopeAttachmentFactory final : public RenderingScopeAttachmentFactory {
public:
    explicit VkDeviceScopeAttachmentFactory(VkDevice logicalDevice)
        : m_logical_device(logicalDevice) {
    }

    [[nodiscard]] std::expected<VkImageView, std::string_view> createImageView(
        VkImage image, VkFormat format, VkImageAspectFlags aspectMask,
        std::uint32_t baseMipLevel, std::uint32_t mipLevelCount,
        std::uint32_t baseArrayLayer, std::uint32_t arrayLayerCount) override;

    void destroyImageView(VkImageView imageView) noexcept override;

private:
    VkDevice m_logical_device;
};

} // namespace BarriEww
