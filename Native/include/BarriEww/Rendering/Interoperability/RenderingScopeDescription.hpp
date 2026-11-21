#pragma once

#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one RenderingScope48 record: a frozen render area and its attachment slice.
 */
struct RenderingScopeDescription {
    std::uint64_t m_pass_identifier = 0u;
    std::uint64_t m_scope_identifier = 0u;
    std::int32_t m_area_x = 0;
    std::int32_t m_area_y = 0;
    std::uint32_t m_area_width = 0u;
    std::uint32_t m_area_height = 0u;
    PlanWindow m_attachment_window;

    /**
     * @return bool Whether the scope names a pass and a positive frozen rectangle
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_pass_identifier != 0u && m_scope_identifier != 0u && m_area_x >= 0
            && m_area_y >= 0 && m_area_width != 0u && m_area_height != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
