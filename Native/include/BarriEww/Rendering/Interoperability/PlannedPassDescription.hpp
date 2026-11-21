#pragma once

#include "BarriEww/Rendering/Graph/RenderingVocabulary.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one PlannedPass64 record of the 0.2 realize request.
 */
struct PlannedPassDescription {
    std::uint64_t m_pass_identifier = 0u;
    std::uint32_t m_stable_order_index = 0u;
    Graph::PassExecutionDomain m_execution_domain = Graph::PassExecutionDomain::GRAPHICS;
    std::uint32_t m_flags = 0u;
    PlanWindow m_scope_window;
    PlanWindow m_use_window;
    PlanWindow m_predecessor_window;
    PlanWindow m_synchronization_window;
    std::uint32_t m_execution_order_index = 0u;

    /**
     * @return bool Whether the record carries a live pass with defined flag bits
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_pass_identifier != 0u
            && (m_flags & ~(Graph::m_planned_pass_flag_side_effect
                    | Graph::m_planned_pass_flag_retained_output)) == 0u;
    }

    /**
     * @return bool Whether this pass declares the side effect flag
     */
    [[nodiscard]] constexpr bool hasSideEffect() const noexcept {
        return (m_flags & Graph::m_planned_pass_flag_side_effect) != 0u;
    }

    /**
     * @return bool Whether this pass requires its output to stay retained
     */
    [[nodiscard]] constexpr bool hasRetainedOutput() const noexcept {
        return (m_flags & Graph::m_planned_pass_flag_retained_output) != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
