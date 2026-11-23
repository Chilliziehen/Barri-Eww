#pragma once

#include <cstdint>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Validated mirror of one ExecutionDependency24 record. The predecessor token must already be
 * registered; no future bare sequence is accepted.
 */
struct ExecutionDependency {
    std::uint64_t m_predecessor_ticket_token = 0u;
    std::uint64_t m_predecessor_batch_identifier = 0u;
    std::uint64_t m_dependent_batch_identifier = 0u;

    /**
     * @return bool Whether every identity is positive
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_predecessor_ticket_token != 0u
            && m_predecessor_batch_identifier != 0u && m_dependent_batch_identifier != 0u;
    }
};

} // namespace BarriEww::Rendering::Interoperability
