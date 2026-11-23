#include "BarriEww/Vulkan/VulkanImageMapping.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>

using namespace BarriEww;
using BarriEww::Rendering::Interoperability::ResourceDriver;

TEST_CASE("Neutral image usage bits map onto Vulkan image usage flags") {
    REQUIRE(mapImageUsageMask(1ull).value() == VK_IMAGE_USAGE_SAMPLED_BIT);
    REQUIRE(mapImageUsageMask(2ull).value() == VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT);
    REQUIRE(mapImageUsageMask(4ull).value() == VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT);
    REQUIRE(mapImageUsageMask(8ull).value() == VK_IMAGE_USAGE_STORAGE_BIT);
    REQUIRE(mapImageUsageMask(128ull).value() == VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
    REQUIRE(mapImageUsageMask(256ull).value() == VK_IMAGE_USAGE_TRANSFER_DST_BIT);
    const auto combined = mapImageUsageMask(1ull | 2ull | 256ull);
    REQUIRE(combined.has_value());
    REQUIRE((combined.value() & VK_IMAGE_USAGE_SAMPLED_BIT) != 0u);
    REQUIRE((combined.value() & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) != 0u);
    REQUIRE((combined.value() & VK_IMAGE_USAGE_TRANSFER_DST_BIT) != 0u);

    REQUIRE_FALSE(mapImageUsageMask(0u).has_value());
    REQUIRE_FALSE(mapImageUsageMask(1024ull).has_value());
    REQUIRE_FALSE(mapImageUsageMask(2048ull).has_value());
}

TEST_CASE("Neutral image dimension and sample count map onto Vulkan enums") {
    REQUIRE(mapImageType(1u).value() == VK_IMAGE_TYPE_1D);
    REQUIRE(mapImageType(2u).value() == VK_IMAGE_TYPE_2D);
    REQUIRE(mapImageType(3u).value() == VK_IMAGE_TYPE_3D);
    REQUIRE_FALSE(mapImageType(4u).has_value());

    REQUIRE(mapImageSampleCount(1u).value() == VK_SAMPLE_COUNT_1_BIT);
    REQUIRE(mapImageSampleCount(2u).value() == VK_SAMPLE_COUNT_2_BIT);
    REQUIRE(mapImageSampleCount(4u).value() == VK_SAMPLE_COUNT_4_BIT);
    REQUIRE(mapImageSampleCount(8u).value() == VK_SAMPLE_COUNT_8_BIT);
    REQUIRE_FALSE(mapImageSampleCount(3u).has_value());
}

TEST_CASE("Image create info derives extent, layers and usage from the request") {
    ResourceDriver::ImageAllocationRequest request;
    request.m_format = 1u;
    request.m_width = 320u;
    request.m_height = 240u;
    request.m_depth = 1u;
    request.m_mipmap_level_count = 1u;
    request.m_layer_count = 1u;
    request.m_sample_count = 1u;
    request.m_dimension = 2u;
    request.m_usage_mask = 1ull | 2ull;

    const auto createInfo = createImageCreateInfo(request, VK_IMAGE_USAGE_SAMPLED_BIT);
    REQUIRE(createInfo.has_value());
    REQUIRE(createInfo->imageType == VK_IMAGE_TYPE_2D);
    REQUIRE(createInfo->format == VK_FORMAT_R8G8B8A8_UNORM);
    REQUIRE(createInfo->extent.width == 320u);
    REQUIRE(createInfo->extent.height == 240u);
    REQUIRE(createInfo->extent.depth == 1u);
    REQUIRE(createInfo->arrayLayers == 1u);
    REQUIRE(createInfo->tiling == VK_IMAGE_TILING_OPTIMAL);

    ResourceDriver::ImageAllocationRequest volume = request;
    volume.m_dimension = 3u;
    volume.m_depth = 16u;
    volume.m_layer_count = 4u;
    const auto volumeInfo = createImageCreateInfo(volume, VK_IMAGE_USAGE_SAMPLED_BIT);
    REQUIRE(volumeInfo.has_value());
    REQUIRE(volumeInfo->imageType == VK_IMAGE_TYPE_3D);
    REQUIRE(volumeInfo->arrayLayers == 1u);
    REQUIRE(volumeInfo->extent.depth == 16u);

    ResourceDriver::ImageAllocationRequest unknownFormat = request;
    unknownFormat.m_format = 99u;
    REQUIRE_FALSE(createImageCreateInfo(unknownFormat, VK_IMAGE_USAGE_SAMPLED_BIT)
                      .has_value());
    ResourceDriver::ImageAllocationRequest zeroWidth = request;
    zeroWidth.m_width = 0u;
    REQUIRE_FALSE(createImageCreateInfo(zeroWidth, VK_IMAGE_USAGE_SAMPLED_BIT).has_value());
}
