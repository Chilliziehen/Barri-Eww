#include "BarriEww/Vulkan/VulkanCapabilityMapping.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"
#include "BarriEww/Vulkan/VulkanDeviceCapabilityProvider.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <vector>

using namespace BarriEww;

TEST_CASE("Queue flags map onto neutral operation bits") {
    REQUIRE(mapQueueOperationBits(VK_QUEUE_GRAPHICS_BIT) == 1u);
    REQUIRE(mapQueueOperationBits(VK_QUEUE_COMPUTE_BIT) == 2u);
    REQUIRE(mapQueueOperationBits(VK_QUEUE_TRANSFER_BIT) == 4u);
    REQUIRE(mapQueueOperationBits(VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT
                                  | VK_QUEUE_TRANSFER_BIT)
            == 7u);
    REQUIRE(mapQueueOperationBits(0u) == 0u);
}

TEST_CASE("Device feature switches map onto the neutral feature mask") {
    VulkanCapabilityInputs inputs;
    REQUIRE(mapEnabledFeatureMask(inputs) == 0u);

    inputs.m_dynamic_rendering_enabled = true;
    inputs.m_synchronization_two_enabled = true;
    REQUIRE(mapEnabledFeatureMask(inputs)
            == (Rendering::Interoperability::RuntimeCreate::m_capability_dynamic_rendering
                | Rendering::Interoperability::RuntimeCreate::m_capability_synchronization_two));

    inputs.m_buffer_device_address_enabled = true;
    inputs.m_descriptor_indexing_enabled = true;
    inputs.m_timeline_semaphore_enabled = true;
    inputs.m_ray_tracing_enabled = true;
    inputs.m_dynamic_rendering_extension_enabled = true;
    REQUIRE(mapEnabledFeatureMask(inputs)
            == Rendering::Interoperability::RuntimeCreate::m_defined_capability_bits);
}

TEST_CASE("Format features map onto neutral usage bits and switches") {
    VulkanFormatCapabilityInput format;
    format.m_format_code = 1u;
    format.m_features = VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT
        | VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_TRANSFER_SRC_BIT
        | VK_FORMAT_FEATURE_TRANSFER_DST_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT;
    format.m_supported_sample_counts = 1u | 2u | 4u;
    format.m_is_comparison_sampled = false;

    const auto capabilities = buildFormatCapabilities(format);

    REQUIRE(capabilities.m_format_code == 1u);
    REQUIRE(capabilities.m_supported_usage_bits == (1u | 2u | 128u | 256u));
    REQUIRE(capabilities.m_supported_sample_count_bits == (1u | 2u | 4u));
    REQUIRE(capabilities.m_is_filterable);
    REQUIRE_FALSE(capabilities.m_is_comparison_sampled);

    VulkanFormatCapabilityInput depthFormat;
    depthFormat.m_format_code = 5u;
    depthFormat.m_features =
        VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT;
    depthFormat.m_supported_sample_counts = 1u;
    depthFormat.m_is_comparison_sampled = true;
    const auto depthCapabilities = buildFormatCapabilities(depthFormat);
    REQUIRE(depthCapabilities.m_supported_usage_bits == (1u | 4u));
    REQUIRE_FALSE(depthCapabilities.m_is_filterable);
    REQUIRE(depthCapabilities.m_is_comparison_sampled);
}

TEST_CASE("Device capabilities carry limits, features and the format count") {
    VulkanCapabilityInputs inputs;
    inputs.m_device_generation = 7u;
    inputs.m_graphics_queue_identifier = 1u;
    inputs.m_graphics_queue_flags =
        VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT | VK_QUEUE_TRANSFER_BIT;
    inputs.m_maximum_image_dimension = 16384u;
    inputs.m_maximum_color_attachments = 8u;
    inputs.m_maximum_storage_buffer_range = 1ull << 30u;
    inputs.m_uniform_buffer_offset_alignment = 256u;
    inputs.m_storage_buffer_offset_alignment = 16u;
    inputs.m_dynamic_rendering_enabled = true;

    std::vector<VulkanFormatCapabilityInput> formats(2u);
    formats[0].m_format_code = 1u;
    formats[1].m_format_code = 5u;

    const auto capabilities = buildDeviceCapabilities(inputs, formats);

    REQUIRE(capabilities.m_device_generation == 7u);
    REQUIRE(capabilities.m_graphics_queue_identifier == 1u);
    REQUIRE(capabilities.m_graphics_queue_operation_bits == 7u);
    REQUIRE(capabilities.m_maximum_image_dimension == 16384u);
    REQUIRE(capabilities.m_maximum_color_attachment_count == 8u);
    REQUIRE(capabilities.m_maximum_storage_buffer_range == (1ull << 30u));
    REQUIRE(capabilities.m_uniform_buffer_offset_alignment == 256u);
    REQUIRE(capabilities.m_storage_buffer_offset_alignment == 16u);
    REQUIRE(capabilities.m_enabled_feature_mask
            == Rendering::Interoperability::RuntimeCreate::m_capability_dynamic_rendering);
    REQUIRE(capabilities.m_first_format == 0u);
    REQUIRE(capabilities.m_format_count == 2u);
}

TEST_CASE("Vulkan capability provider refuses unusable handles without calling Vulkan") {
    Rendering::Interoperability::RuntimeCreate create;
    create.m_device_generation = 7u;
    VulkanDeviceCapabilityProvider provider;

    const auto facts = provider.query(create);

    REQUIRE_FALSE(facts.has_value());
}
