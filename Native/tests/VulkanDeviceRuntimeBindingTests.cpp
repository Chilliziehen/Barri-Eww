#include "BarriEww/Vulkan/VulkanDeviceRuntimeBinding.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>

using namespace BarriEww;

TEST_CASE("Device runtime binding refuses missing handles") {
    const auto missingPhysicalDevice = VulkanDeviceRuntimeBinding::create(
        VK_NULL_HANDLE, VK_NULL_HANDLE, VK_NULL_HANDLE, 0u, 1u);
    REQUIRE_FALSE(missingPhysicalDevice.has_value());
    REQUIRE(missingPhysicalDevice.error() == "physical device handle is required");

    const auto missingLogicalDevice =
        VulkanDeviceRuntimeBinding::create(reinterpret_cast<VkPhysicalDevice>(1),
                                          VK_NULL_HANDLE, VK_NULL_HANDLE, 0u, 1u);
    REQUIRE_FALSE(missingLogicalDevice.has_value());
    REQUIRE(missingLogicalDevice.error() == "logical device handle is required");

    const auto missingQueue = VulkanDeviceRuntimeBinding::create(
        reinterpret_cast<VkPhysicalDevice>(1), reinterpret_cast<VkDevice>(1), VK_NULL_HANDLE, 0u,
        1u);
    REQUIRE_FALSE(missingQueue.has_value());
    REQUIRE(missingQueue.error() == "graphics queue handle is required");
}

TEST_CASE("Device runtime binding requires a device generation") {
    const auto missingGeneration = VulkanDeviceRuntimeBinding::create(
        reinterpret_cast<VkPhysicalDevice>(1), reinterpret_cast<VkDevice>(1),
        reinterpret_cast<VkQueue>(1), 0u, 0u);
    REQUIRE_FALSE(missingGeneration.has_value());
    REQUIRE(missingGeneration.error() == "device generation must be positive");
}
