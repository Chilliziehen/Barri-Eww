#pragma once

#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one SubmissionBatch64 record: stable order, its task slice and the
 * predecessor and use windows it submits with.
 */
struct SubmissionBatch {
    std::uint64_t m_batch_identifier = 0u;
    std::uint64_t m_pass_identifier = 0u;
    std::uint32_t m_stable_order_index = 0u;
    PlanWindow m_task_window;
    PlanWindow m_predecessor_window;
    PlanWindow m_use_window;
    std::uint32_t m_flags = 0u;

    /**
     * @return bool Whether the identities and the flag word are coherent
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_batch_identifier != 0u && m_pass_identifier != 0u && m_flags == 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
