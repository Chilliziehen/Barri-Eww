#include "BarriEww/Vulkan/VulkanCapabilityMapping.hpp"

#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Interoperability/RuntimeCreate.hpp"

namespace BarriEww {

std::uint64_t mapQueueOperationBits(VkQueueFlags queueFlags) noexcept {
    std::uint64_t operationBits = 0u;
    if ((queueFlags & VK_QUEUE_GRAPHICS_BIT) != 0u) {
        operationBits |= 1u;
    }
    if ((queueFlags & VK_QUEUE_COMPUTE_BIT) != 0u) {
        operationBits |= 2u;
    }
    if ((queueFlags & VK_QUEUE_TRANSFER_BIT) != 0u) {
        operationBits |= 4u;
    }
    return operationBits;
}

std::uint64_t mapEnabledFeatureMask(const VulkanCapabilityInputs& inputs) noexcept {
    std::uint64_t featureMask = 0u;
    if (inputs.m_dynamic_rendering_enabled) {
        featureMask |= Rendering::Interoperability::RuntimeCreate::m_capability_dynamic_rendering;
    }
    if (inputs.m_synchronization_two_enabled) {
        featureMask |=
            Rendering::Interoperability::RuntimeCreate::m_capability_synchronization_two;
    }
    if (inputs.m_buffer_device_address_enabled) {
        featureMask |=
            Rendering::Interoperability::RuntimeCreate::m_capability_buffer_device_address;
    }
    if (inputs.m_descriptor_indexing_enabled) {
        featureMask |=
            Rendering::Interoperability::RuntimeCreate::m_capability_descriptor_indexing;
    }
    if (inputs.m_timeline_semaphore_enabled) {
        featureMask |=
            Rendering::Interoperability::RuntimeCreate::m_capability_timeline_semaphore;
    }
    if (inputs.m_ray_tracing_enabled) {
        featureMask |= Rendering::Interoperability::RuntimeCreate::m_capability_ray_tracing;
    }
    if (inputs.m_dynamic_rendering_extension_enabled) {
        featureMask |= Rendering::Interoperability::RuntimeCreate::
            m_capability_dynamic_rendering_extension;
    }
    return featureMask;
}

Rendering::Interoperability::FormatCapabilitiesDescription buildFormatCapabilities(
    const VulkanFormatCapabilityInput& format) noexcept {
    Rendering::Interoperability::FormatCapabilitiesDescription capabilities;
    capabilities.m_format_code = format.m_format_code;
    capabilities.m_supported_sample_count_bits = format.m_supported_sample_counts;
    std::uint64_t usageBits = 0u;
    if ((format.m_features & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) != 0u) {
        usageBits |= 1u;
    }
    if ((format.m_features & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT) != 0u) {
        usageBits |= 2u;
    }
    if ((format.m_features & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT) != 0u) {
        usageBits |= 4u;
    }
    if ((format.m_features & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) != 0u) {
        usageBits |= 8u;
    }
    if ((format.m_features & VK_FORMAT_FEATURE_TRANSFER_SRC_BIT) != 0u) {
        usageBits |= 128u;
    }
    if ((format.m_features & VK_FORMAT_FEATURE_TRANSFER_DST_BIT) != 0u) {
        usageBits |= 256u;
    }
    capabilities.m_supported_usage_bits = usageBits;
    capabilities.m_is_filterable =
        (format.m_features & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) != 0u;
    capabilities.m_is_comparison_sampled = format.m_is_comparison_sampled;
    return capabilities;
}

Rendering::Interoperability::DeviceCapabilitiesDescription buildDeviceCapabilities(
    const VulkanCapabilityInputs& inputs,
    const std::vector<VulkanFormatCapabilityInput>& formats) noexcept {
    Rendering::Interoperability::DeviceCapabilitiesDescription capabilities;
    capabilities.m_device_generation = inputs.m_device_generation;
    capabilities.m_graphics_queue_identifier = inputs.m_graphics_queue_identifier;
    capabilities.m_maximum_image_dimension = inputs.m_maximum_image_dimension;
    capabilities.m_graphics_queue_operation_bits =
        mapQueueOperationBits(inputs.m_graphics_queue_flags);
    capabilities.m_maximum_color_attachment_count = inputs.m_maximum_color_attachments;
    capabilities.m_maximum_storage_buffer_range = inputs.m_maximum_storage_buffer_range;
    capabilities.m_uniform_buffer_offset_alignment = inputs.m_uniform_buffer_offset_alignment;
    capabilities.m_storage_buffer_offset_alignment = inputs.m_storage_buffer_offset_alignment;
    capabilities.m_enabled_feature_mask = mapEnabledFeatureMask(inputs);
    capabilities.m_first_format = 0u;
    capabilities.m_format_count = static_cast<std::uint32_t>(formats.size());
    return capabilities;
}

} // namespace BarriEww
