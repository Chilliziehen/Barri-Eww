#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one RuntimeCreate128 record. Borrowed device handles appear only here; a zero
 * present queue and surface mean the runtime is headless.
 */
struct RuntimeCreate {
    static constexpr std::uint64_t m_capability_dynamic_rendering = 1ull;
    static constexpr std::uint64_t m_capability_synchronization_two = 2ull;
    static constexpr std::uint64_t m_capability_buffer_device_address = 4ull;
    static constexpr std::uint64_t m_capability_descriptor_indexing = 8ull;
    static constexpr std::uint64_t m_capability_timeline_semaphore = 16ull;
    static constexpr std::uint64_t m_capability_ray_tracing = 32ull;
    static constexpr std::uint64_t m_capability_dynamic_rendering_extension = 64ull;
    static constexpr std::uint64_t m_defined_capability_bits =
        m_capability_dynamic_rendering | m_capability_synchronization_two
        | m_capability_buffer_device_address | m_capability_descriptor_indexing
        | m_capability_timeline_semaphore | m_capability_ray_tracing
        | m_capability_dynamic_rendering_extension;

    std::uint64_t m_instance_handle = 0u;
    std::uint64_t m_physical_device_handle = 0u;
    std::uint64_t m_logical_device_handle = 0u;
    std::uint64_t m_graphics_queue_handle = 0u;
    std::uint64_t m_present_queue_handle = 0u;
    std::uint64_t m_surface_handle = 0u;
    std::uint64_t m_device_generation = 0u;
    std::uint64_t m_host_owner_generation = 0u;
    std::uint32_t m_graphics_queue_family = 0u;
    std::uint32_t m_present_queue_family = 0u;
    std::uint32_t m_worker_count = 0u;
    std::uint32_t m_queue_capacity = 0u;
    std::uint32_t m_maximum_frames_in_flight = 0u;
    std::uint32_t m_enabled_api_version = 0u;
    std::uint64_t m_maximum_tasks_per_execution = 0u;
    std::uint64_t m_maximum_input_bytes = 0u;
    std::uint64_t m_maximum_resource_count = 0u;
    std::uint64_t m_enabled_capability_mask = 0u;
    std::uint64_t m_shutdown_timeout_nanoseconds = 0u;

    /**
     * @return bool Whether the borrowed handles, generations and budgets are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_instance_handle == 0u || m_physical_device_handle == 0u
            || m_logical_device_handle == 0u || m_graphics_queue_handle == 0u) {
            return false;
        }
        if ((m_present_queue_handle == 0u) != (m_surface_handle == 0u)) {
            return false;
        }
        if (m_device_generation == 0u || m_host_owner_generation == 0u
            || m_worker_count == 0u || m_queue_capacity == 0u
            || m_maximum_frames_in_flight == 0u || m_enabled_api_version == 0u) {
            return false;
        }
        if (m_maximum_tasks_per_execution == 0u || m_maximum_input_bytes == 0u
            || m_maximum_resource_count == 0u || m_shutdown_timeout_nanoseconds == 0u) {
            return false;
        }
        return (m_enabled_capability_mask & ~m_defined_capability_bits) == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
