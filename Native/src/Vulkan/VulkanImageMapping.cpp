#include "BarriEww/Vulkan/VulkanImageMapping.hpp"

#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"

namespace BarriEww {
namespace {

constexpr std::uint64_t m_neutral_sampled = 1u;
constexpr std::uint64_t m_neutral_color_attachment = 2u;
constexpr std::uint64_t m_neutral_depth_stencil_attachment = 4u;
constexpr std::uint64_t m_neutral_storage = 8u;
constexpr std::uint64_t m_neutral_transfer_source = 128u;
constexpr std::uint64_t m_neutral_transfer_destination = 256u;
constexpr std::uint64_t m_defined_image_usage_bits = m_neutral_sampled
    | m_neutral_color_attachment | m_neutral_depth_stencil_attachment | m_neutral_storage
    | m_neutral_transfer_source | m_neutral_transfer_destination;

} // namespace

std::optional<VkImageUsageFlags> mapImageUsageMask(std::uint64_t usageMask) noexcept {
    if (usageMask == 0u || (usageMask & ~m_defined_image_usage_bits) != 0u) {
        return std::nullopt;
    }
    VkImageUsageFlags flags = 0u;
    if ((usageMask & m_neutral_sampled) != 0u) {
        flags |= VK_IMAGE_USAGE_SAMPLED_BIT;
    }
    if ((usageMask & m_neutral_color_attachment) != 0u) {
        flags |= VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    }
    if ((usageMask & m_neutral_depth_stencil_attachment) != 0u) {
        flags |= VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
    }
    if ((usageMask & m_neutral_storage) != 0u) {
        flags |= VK_IMAGE_USAGE_STORAGE_BIT;
    }
    if ((usageMask & m_neutral_transfer_source) != 0u) {
        flags |= VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
    }
    if ((usageMask & m_neutral_transfer_destination) != 0u) {
        flags |= VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    }
    return flags;
}

std::optional<VkImageType> mapImageType(std::uint32_t dimension) noexcept {
    switch (dimension) {
        case 1u: return VK_IMAGE_TYPE_1D;
        case 2u: return VK_IMAGE_TYPE_2D;
        case 3u: return VK_IMAGE_TYPE_3D;
        default: return std::nullopt;
    }
}

std::optional<VkSampleCountFlagBits> mapImageSampleCount(std::uint32_t sampleCount) noexcept {
    switch (sampleCount) {
        case 1u: return VK_SAMPLE_COUNT_1_BIT;
        case 2u: return VK_SAMPLE_COUNT_2_BIT;
        case 4u: return VK_SAMPLE_COUNT_4_BIT;
        case 8u: return VK_SAMPLE_COUNT_8_BIT;
        default: return std::nullopt;
    }
}

std::optional<VkImageCreateInfo> createImageCreateInfo(
    const Rendering::Interoperability::ResourceDriver::ImageAllocationRequest& request,
    VkImageUsageFlags usageFlags) noexcept {
    const std::optional<VkImageType> imageType = mapImageType(request.m_dimension);
    const std::optional<VkSampleCountFlagBits> sampleCount =
        mapImageSampleCount(request.m_sample_count);
    const auto format = static_cast<CommandStreamImageFormat>(request.m_format);
    const VkFormat vulkanFormat = mapCommandStreamImageFormat(format);
    if (!imageType.has_value() || !sampleCount.has_value()
        || vulkanFormat == VK_FORMAT_UNDEFINED || request.m_width == 0u
        || request.m_height == 0u || request.m_depth == 0u
        || request.m_mipmap_level_count == 0u || request.m_layer_count == 0u) {
        return std::nullopt;
    }
    VkImageCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    createInfo.imageType = imageType.value();
    createInfo.format = vulkanFormat;
    createInfo.extent.width = request.m_width;
    createInfo.extent.height = request.m_height;
    createInfo.extent.depth = request.m_depth;
    createInfo.mipLevels = request.m_mipmap_level_count;
    createInfo.arrayLayers = imageType.value() == VK_IMAGE_TYPE_2D ? request.m_layer_count : 1u;
    createInfo.samples = sampleCount.value();
    createInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
    createInfo.usage = usageFlags;
    createInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    createInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    return createInfo;
}

} // namespace BarriEww
