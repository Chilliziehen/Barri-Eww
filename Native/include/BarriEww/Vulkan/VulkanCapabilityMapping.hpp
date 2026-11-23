#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingResponseEncoder.hpp"

#include <cstdint>
#include <vector>

#include <vulkan/vulkan.h>

namespace BarriEww {

/**
 * @note ThreadSafety: Pure functions; safe to call from any thread.
 * Neutral capability bits derived from Vulkan facts. Nothing here queries a device; the caller
 * reads the physical-device properties and features once and passes them in.
 */
struct VulkanCapabilityInputs {
    std::uint64_t m_device_generation = 0u;
    std::uint32_t m_graphics_queue_identifier = 0u;
    VkQueueFlags m_graphics_queue_flags = 0u;
    std::uint32_t m_maximum_image_dimension = 0u;
    std::uint32_t m_maximum_color_attachments = 0u;
    std::uint64_t m_maximum_storage_buffer_range = 0u;
    std::uint64_t m_uniform_buffer_offset_alignment = 0u;
    std::uint64_t m_storage_buffer_offset_alignment = 0u;
    bool m_dynamic_rendering_enabled = false;
    bool m_synchronization_two_enabled = false;
    bool m_buffer_device_address_enabled = false;
    bool m_descriptor_indexing_enabled = false;
    bool m_timeline_semaphore_enabled = false;
    bool m_ray_tracing_enabled = false;
    bool m_dynamic_rendering_extension_enabled = false;
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One format the device actually supports, with the sample counts and usages it was verified for.
 */
struct VulkanFormatCapabilityInput {
    std::uint32_t m_format_code = 0u;
    VkFormatFeatureFlags m_features = 0u;
    std::uint32_t m_supported_sample_counts = 0u;
    bool m_is_comparison_sampled = false;
};

/**
 * @param const VulkanCapabilityInputs& inputs Read-back device facts
 * @return std::uint64_t Neutral queue operation bits (GRAPHICS/COMPUTE/TRANSFER)
 */
[[nodiscard]] std::uint64_t mapQueueOperationBits(VkQueueFlags queueFlags) noexcept;

/**
 * @param const VulkanCapabilityInputs& inputs Read-back device facts
 * @return std::uint64_t Neutral enabled feature mask
 */
[[nodiscard]] std::uint64_t mapEnabledFeatureMask(
    const VulkanCapabilityInputs& inputs) noexcept;

/**
 * @param VulkanCapabilityInputs inputs Borrowed device facts
 * @param std::vector<VulkanFormatCapabilityInput> formats Supported neutral formats
 * @return Rendering::Interoperability::DeviceCapabilitiesDescription Neutral capabilities whose
 *         format table indexes the given rows
 */
[[nodiscard]] Rendering::Interoperability::DeviceCapabilitiesDescription buildDeviceCapabilities(
    const VulkanCapabilityInputs& inputs,
    const std::vector<VulkanFormatCapabilityInput>& formats) noexcept;

/**
 * @param const VulkanFormatCapabilityInput& format One verified format
 * @return Rendering::Interoperability::FormatCapabilitiesDescription Neutral format capabilities
 */
[[nodiscard]] Rendering::Interoperability::FormatCapabilitiesDescription buildFormatCapabilities(
    const VulkanFormatCapabilityInput& format) noexcept;

} // namespace BarriEww
