#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Contiguous window inside a section of the same request: a first index and an item count.
 */
struct PlanWindow {
    std::uint32_t m_first_index = 0u;
    std::uint32_t m_item_count = 0u;

    /**
     * @return std::uint32_t Exclusive end index of the window
     */
    [[nodiscard]] constexpr std::uint32_t getEndIndex() const noexcept {
        return m_first_index + m_item_count;
    }

    /**
     * @return bool Whether the window is empty
     */
    [[nodiscard]] constexpr bool isEmpty() const noexcept {
        return m_item_count == 0u;
    }

    friend constexpr bool operator==(const PlanWindow& leftWindow,
                                     const PlanWindow& rightWindow) noexcept {
        return leftWindow.m_first_index == rightWindow.m_first_index
            && leftWindow.m_item_count == rightWindow.m_item_count;
    }
};

} // namespace BarriEww::Rendering::Interoperability
