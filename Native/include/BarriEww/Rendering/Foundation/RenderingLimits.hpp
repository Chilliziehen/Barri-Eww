#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; one instance is captured per execution.
 * Per-execution budgets mirrored from the Java configuration. Defaults are development
 * baselines, not hardware limits.
 */
struct RenderingLimits {
    std::uint32_t m_maximum_pass_count = 0u;
    std::uint32_t m_maximum_resource_count = 0u;
    std::uint32_t m_maximum_resource_access_count = 0u;
    std::uint32_t m_maximum_resource_partition_count = 0u;
    std::uint32_t m_maximum_task_count = 0u;
    std::uint64_t m_maximum_upload_byte_count = 0u;
    std::uint64_t m_maximum_command_byte_count = 0u;
    std::uint32_t m_maximum_in_flight_execution_count = 0u;
    std::uint32_t m_maximum_replan_attempt_count = 0u;
    std::uint32_t m_maximum_history_version_count = 0u;
    std::uint32_t m_maximum_asset_dependency_depth = 0u;
    std::uint64_t m_maximum_retired_byte_count = 0u;

    /**
     * @return RenderingLimits Development baseline matching the Java defaults
     */
    [[nodiscard]] static constexpr RenderingLimits createDevelopmentDefaults() noexcept {
        return RenderingLimits{512u, 65536u, 262144u, 65536u, 16384u, 268435456u, 67108864u,
                               3u, 2u, 8u, 128u, 536870912u};
    }

    /**
     * @return bool Whether every budget is positive
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_maximum_pass_count != 0u && m_maximum_resource_count != 0u
            && m_maximum_resource_access_count != 0u
            && m_maximum_resource_partition_count != 0u
            && m_maximum_task_count != 0u && m_maximum_upload_byte_count != 0u
            && m_maximum_command_byte_count != 0u
            && m_maximum_in_flight_execution_count != 0u
            && m_maximum_replan_attempt_count != 0u
            && m_maximum_history_version_count != 0u
            && m_maximum_asset_dependency_depth != 0u
            && m_maximum_retired_byte_count != 0u;
    }
};

} // namespace BarriEww::Rendering::Foundation
