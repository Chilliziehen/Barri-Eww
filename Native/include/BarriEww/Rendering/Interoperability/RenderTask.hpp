#pragma once

#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one RenderTask96 record. Upload tasks carry no scope or command stream and
 * at least one upload; every other kind carries a command stream and no uploads.
 */
struct RenderTask {
    static constexpr std::uint32_t m_kind_graphics = 1u;
    static constexpr std::uint32_t m_kind_compute = 2u;
    static constexpr std::uint32_t m_kind_copy = 3u;
    static constexpr std::uint32_t m_kind_ray_tracing = 4u;
    static constexpr std::uint32_t m_kind_upload = 5u;

    std::uint64_t m_task_identifier = 0u;
    std::uint64_t m_pass_identifier = 0u;
    std::uint64_t m_batch_identifier = 0u;
    std::uint64_t m_execution_order_key = 0u;
    std::uint64_t m_scope_identifier = 0u;
    std::uint32_t m_command_stream_index = 0u;
    std::uint32_t m_task_kind = m_kind_graphics;
    PlanWindow m_use_window;
    PlanWindow m_dependency_window;
    std::uint32_t m_flags = 0u;
    PlanWindow m_upload_window;

    /**
     * @return bool Whether the identities, the kind and its windows are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        if (m_task_identifier == 0u || m_pass_identifier == 0u || m_batch_identifier == 0u
            || m_flags != 0u) {
            return false;
        }
        if (m_task_kind == m_kind_upload) {
            return m_scope_identifier == 0u
                && m_command_stream_index == 0xFFFFFFFFu
                && m_upload_window.m_item_count != 0u;
        }
        const bool isKnownKind = (m_task_kind >= m_kind_graphics
                                     && m_task_kind <= m_kind_copy)
            || m_task_kind == m_kind_ray_tracing;
        return isKnownKind && m_command_stream_index != 0xFFFFFFFFu
            && m_upload_window.m_item_count == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
