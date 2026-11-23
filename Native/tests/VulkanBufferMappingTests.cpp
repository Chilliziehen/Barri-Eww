#include "BarriEww/Vulkan/VulkanBufferMapping.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>

using namespace BarriEww;

TEST_CASE("Neutral buffer usage bits map onto Vulkan usage flags") {
    REQUIRE(mapBufferUsageMask(1ull).value() == VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT);
    REQUIRE(mapBufferUsageMask(128ull).value() == VK_BUFFER_USAGE_TRANSFER_SRC_BIT);
    REQUIRE(mapBufferUsageMask(256ull).value() == VK_BUFFER_USAGE_TRANSFER_DST_BIT);
    REQUIRE(mapBufferUsageMask(512ull).value() == VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT);
    REQUIRE(mapBufferUsageMask(16ull).value() == VK_BUFFER_USAGE_VERTEX_BUFFER_BIT);
    REQUIRE(mapBufferUsageMask(32ull).value() == VK_BUFFER_USAGE_INDEX_BUFFER_BIT);
    REQUIRE(mapBufferUsageMask(64ull).value() == VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT);
    REQUIRE(mapBufferUsageMask(4096ull).value()
            == VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT);
    const auto combined = mapBufferUsageMask(1ull | 128ull | 512ull);
    REQUIRE(combined.has_value());
    REQUIRE((combined.value() & VK_BUFFER_USAGE_TRANSFER_SRC_BIT) != 0u);
    REQUIRE((combined.value() & VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT) != 0u);
    REQUIRE((combined.value() & VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT) != 0u);

    REQUIRE_FALSE(mapBufferUsageMask(0u).has_value());
    REQUIRE_FALSE(mapBufferUsageMask(1ull << 40u).has_value());
}

TEST_CASE("Neutral memory kinds map onto Vulkan memory properties") {
    REQUIRE(bufferMemoryProperties(0u) == VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    REQUIRE(bufferMemoryProperties(1u) == VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    REQUIRE(bufferMemoryProperties(2u)
            == (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT));
    REQUIRE(bufferMemoryProperties(3u)
            == (VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_CACHED_BIT));
    REQUIRE_FALSE(bufferMemoryProperties(4u).has_value());
}

TEST_CASE("Memory type selection honours type bits and required properties") {
    VkPhysicalDeviceMemoryProperties memoryProperties{};
    memoryProperties.memoryTypeCount = 3u;
    memoryProperties.memoryTypes[0].propertyFlags = VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
    memoryProperties.memoryTypes[1].propertyFlags = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
        | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
    memoryProperties.memoryTypes[2].propertyFlags = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
        | VK_MEMORY_PROPERTY_HOST_CACHED_BIT;

    REQUIRE(selectMemoryTypeIndex(memoryProperties, 0b111u,
                                  VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) == 0u);
    REQUIRE(selectMemoryTypeIndex(memoryProperties, 0b111u,
                                  VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                                      | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT) == 1u);
    REQUIRE(selectMemoryTypeIndex(memoryProperties, 0b110u,
                                  VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                                      | VK_MEMORY_PROPERTY_HOST_CACHED_BIT) == 2u);
    REQUIRE_FALSE(selectMemoryTypeIndex(memoryProperties, 0b001u,
                                        VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT)
                      .has_value());
    REQUIRE_FALSE(selectMemoryTypeIndex(memoryProperties, 0b111u,
                                        VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                                            | VK_MEMORY_PROPERTY_PROTECTED_BIT)
                      .has_value());
    REQUIRE_FALSE(selectMemoryTypeIndex(memoryProperties, 0b0u,
                                        VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT)
                      .has_value());
}
