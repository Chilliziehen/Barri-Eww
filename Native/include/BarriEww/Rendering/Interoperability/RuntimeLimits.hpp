#pragma once

#include <array>
#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one RuntimeLimits128 record: the twelve Foundation budgets plus the three
 * Native capacities. Every entry must be positive.
 */
struct RuntimeLimits {
    static constexpr std::size_t m_foundation_limit_count = 12u;

    std::array<std::uint64_t, m_foundation_limit_count> m_foundation_limits{
        0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u};
    std::uint64_t m_maximum_receipt_count = 0u;
    std::uint64_t m_maximum_descriptor_count = 0u;
    std::uint64_t m_maximum_barrier_count = 0u;

    /**
     * @return bool Whether every budget is positive
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        for (const std::uint64_t limit : m_foundation_limits) {
            if (limit == 0u) {
                return false;
            }
        }
        return m_maximum_receipt_count != 0u && m_maximum_descriptor_count != 0u
            && m_maximum_barrier_count != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
