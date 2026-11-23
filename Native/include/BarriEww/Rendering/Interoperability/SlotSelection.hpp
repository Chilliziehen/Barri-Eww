#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one BindingSlot16 or PipelineSlot16 record: the selection and plan it binds.
 */
struct SlotSelection {
    std::uint64_t m_selection_identifier = 0u;
    std::uint64_t m_plan_identifier = 0u;

    /**
     * @return bool Whether both identities are positive
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_selection_identifier != 0u && m_plan_identifier != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
