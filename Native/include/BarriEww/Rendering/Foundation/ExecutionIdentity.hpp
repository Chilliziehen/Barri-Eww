#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Identity of one graph execution. It carries no swapchain image or history slot, so the same
 * definition can be re-executed without changing its business identity.
 */
struct ExecutionIdentity {
    std::uint64_t m_graph_identifier = 0u;
    std::uint64_t m_definition_revision = 0u;
    std::uint64_t m_execution_sequence = 0u;
    std::uint64_t m_view_identifier = 0u;

    /**
     * @return bool Whether every required identity field is non-zero
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_graph_identifier != 0u && m_definition_revision != 0u
            && m_execution_sequence != 0u;
    }

    friend constexpr bool operator==(const ExecutionIdentity& leftIdentity,
                                     const ExecutionIdentity& rightIdentity) noexcept {
        return leftIdentity.m_graph_identifier == rightIdentity.m_graph_identifier
            && leftIdentity.m_definition_revision == rightIdentity.m_definition_revision
            && leftIdentity.m_execution_sequence == rightIdentity.m_execution_sequence
            && leftIdentity.m_view_identifier == rightIdentity.m_view_identifier;
    }

    friend constexpr bool operator!=(const ExecutionIdentity& leftIdentity,
                                     const ExecutionIdentity& rightIdentity) noexcept {
        return !(leftIdentity == rightIdentity);
    }
};

} // namespace BarriEww::Rendering::Foundation
