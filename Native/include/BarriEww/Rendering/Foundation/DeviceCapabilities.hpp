#pragma once

#include "BarriEww/Rendering/Foundation/FormatCapabilities.hpp"
#include "BarriEww/Rendering/Foundation/RenderingFailure.hpp"

#include <cstdint>
#include <expected>
#include <unordered_map>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; valid only for the device generation it describes.
 * Capabilities of the actual enabled logical device. Physical support alone never substitutes for
 * an enabled feature.
 */
struct DeviceCapabilities {
    std::uint64_t m_device_generation = 0u;
    std::uint32_t m_graphics_queue_identifier = 0u;
    std::uint64_t m_graphics_queue_operation_bits = 0u;
    std::uint32_t m_maximum_image_dimension = 0u;
    std::uint32_t m_maximum_color_attachment_count = 0u;
    std::uint64_t m_maximum_storage_buffer_range = 0u;
    std::uint64_t m_uniform_buffer_offset_alignment = 0u;
    std::uint64_t m_storage_buffer_offset_alignment = 0u;
    bool m_is_dynamic_rendering_enabled = false;
    bool m_is_synchronization_two_enabled = false;
    bool m_is_buffer_device_address_enabled = false;
    bool m_is_descriptor_indexing_enabled = false;
    bool m_is_timeline_semaphore_enabled = false;
    bool m_is_ray_tracing_enabled = false;
    std::unordered_map<std::int32_t, FormatCapabilities> m_format_capabilities;

    /**
     * @param std::int32_t formatCode Neutral format code to look up
     * @return std::expected<FormatCapabilities, RenderingFailure> Capabilities or a failure
     */
    [[nodiscard]] std::expected<FormatCapabilities, RenderingFailure> requireFormat(
        std::int32_t formatCode) const {
        const auto formatIterator = m_format_capabilities.find(formatCode);
        if (formatIterator == m_format_capabilities.end()) {
            return std::unexpected(RenderingFailure::create(
                RenderingErrorCode::UNSUPPORTED_CAPABILITY, std::nullopt, 0u, std::nullopt,
                "requireFormat", "format code is not registered"));
        }
        return formatIterator->second;
    }

    /**
     * @param std::uint64_t requiredOperationBits Queue operations the caller needs
     * @return std::expected<void, RenderingFailure> Success or a capability failure
     */
    [[nodiscard]] std::expected<void, RenderingFailure> requireQueueOperations(
        std::uint64_t requiredOperationBits) const {
        if ((m_graphics_queue_operation_bits & requiredOperationBits)
            != requiredOperationBits) {
            return std::unexpected(RenderingFailure::create(
                RenderingErrorCode::UNSUPPORTED_CAPABILITY, std::nullopt, 0u, std::nullopt,
                "requireQueueOperations", "required queue operation bits are not enabled"));
        }
        return {};
    }

    /**
     * @param std::uint64_t deviceGeneration Generation the caller is working with
     * @return std::expected<void, RenderingFailure> Success or a stale-generation failure
     */
    [[nodiscard]] std::expected<void, RenderingFailure> requireSameDevice(
        std::uint64_t deviceGeneration) const {
        if (deviceGeneration != m_device_generation) {
            return std::unexpected(RenderingFailure::create(
                RenderingErrorCode::STALE_HANDLE, std::nullopt, 0u, std::nullopt,
                "requireSameDevice", "device generation differs from this snapshot"));
        }
        return {};
    }
};

} // namespace BarriEww::Rendering::Foundation
