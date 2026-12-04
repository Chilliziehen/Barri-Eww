#include "BarriEww/Vulkan/VulkanSamplerMapping.hpp"

#include <catch2/catch_test_macros.hpp>

#include "BarriEww/CommandStream/CommandStreamCompareOperation.hpp"
#include "BarriEww/Rendering/Bindings/RenderingBindingsVocabulary.hpp"
#include "BarriEww/Rendering/Interoperability/Sampler.hpp"

using BarriEww::Rendering::Bindings::SamplerAddressMode;
using BarriEww::Rendering::Bindings::SamplerBorderColor;
using BarriEww::Rendering::Bindings::SamplerFilter;
using BarriEww::Rendering::Interoperability::Sampler;

TEST_CASE("Sampler mapping encodes the neutral sampler catalog") {
    Sampler sampler;
    sampler.m_min_filter = SamplerFilter::LINEAR;
    sampler.m_mag_filter = SamplerFilter::LINEAR;
    sampler.m_mipmap_mode = SamplerFilter::NEAREST;
    sampler.m_address_u = SamplerAddressMode::MIRRORED_REPEAT;
    sampler.m_address_v = SamplerAddressMode::CLAMP_TO_BORDER;
    sampler.m_address_w = SamplerAddressMode::CLAMP_TO_EDGE;
    sampler.m_comparison_enabled = true;
    sampler.m_comparison_operation = BarriEww::CommandStreamCompareOperation::Less;
    sampler.m_minimum_level = 1.5f;
    sampler.m_maximum_level = 4.0f;
    sampler.m_level_bias = -0.25f;
    sampler.m_anisotropy_enabled = true;
    sampler.m_maximum_anisotropy = 8.0f;
    sampler.m_border_color = SamplerBorderColor::OPAQUE_WHITE;

    VkSamplerCreateInfo createInfo{};
    REQUIRE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));

    REQUIRE(createInfo.sType == VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO);
    REQUIRE(createInfo.minFilter == VK_FILTER_LINEAR);
    REQUIRE(createInfo.magFilter == VK_FILTER_LINEAR);
    REQUIRE(createInfo.mipmapMode == VK_SAMPLER_MIPMAP_MODE_NEAREST);
    REQUIRE(createInfo.addressModeU == VK_SAMPLER_ADDRESS_MODE_MIRRORED_REPEAT);
    REQUIRE(createInfo.addressModeV == VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER);
    REQUIRE(createInfo.addressModeW == VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE);
    REQUIRE(createInfo.compareEnable == VK_TRUE);
    REQUIRE(createInfo.compareOp == VK_COMPARE_OP_LESS);
    REQUIRE(createInfo.minLod == 1.5f);
    REQUIRE(createInfo.maxLod == 4.0f);
    REQUIRE(createInfo.mipLodBias == -0.25f);
    REQUIRE(createInfo.anisotropyEnable == VK_TRUE);
    REQUIRE(createInfo.maxAnisotropy == 8.0f);
    REQUIRE(createInfo.borderColor == VK_BORDER_COLOR_FLOAT_OPAQUE_WHITE);
    REQUIRE(createInfo.unnormalizedCoordinates == VK_FALSE);
}

TEST_CASE("Sampler mapping refuses states outside the catalog") {
    SECTION("anisotropy with a nearest filter") {
        Sampler sampler;
        sampler.m_anisotropy_enabled = true;
        VkSamplerCreateInfo createInfo{};
        REQUIRE_FALSE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
    }
    SECTION("level bounds out of order") {
        Sampler sampler;
        sampler.m_minimum_level = 3.0f;
        sampler.m_maximum_level = 1.0f;
        VkSamplerCreateInfo createInfo{};
        REQUIRE_FALSE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
    }
    SECTION("an unknown filter value") {
        Sampler sampler;
        sampler.m_min_filter = static_cast<SamplerFilter>(9u);
        VkSamplerCreateInfo createInfo{};
        REQUIRE_FALSE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
    }
    SECTION("an unknown address mode value") {
        Sampler sampler;
        sampler.m_address_v = static_cast<SamplerAddressMode>(7u);
        VkSamplerCreateInfo createInfo{};
        REQUIRE_FALSE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
    }
    SECTION("an unknown border colour value") {
        Sampler sampler;
        sampler.m_border_color = static_cast<SamplerBorderColor>(0u);
        VkSamplerCreateInfo createInfo{};
        REQUIRE_FALSE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
    }
    SECTION("comparison without comparison stays ALWAYS") {
        Sampler sampler;
        VkSamplerCreateInfo createInfo{};
        REQUIRE(BarriEww::buildSamplerCreateInfo(sampler, createInfo));
        REQUIRE(createInfo.compareEnable == VK_FALSE);
        REQUIRE(createInfo.compareOp == VK_COMPARE_OP_ALWAYS);
        REQUIRE(createInfo.maxLod == 0.0f);
    }
}
