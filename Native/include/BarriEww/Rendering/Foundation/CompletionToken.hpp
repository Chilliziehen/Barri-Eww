#pragma once

#include <cstdint>
#include <optional>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Evidence that the driver accepted one submission. Reserved but unaccepted sequence numbers must
 * never become business tokens.
 */
struct CompletionToken {
    std::uint64_t m_device_generation = 0u;
    std::uint32_t m_queue_identifier = 0u;
    std::uint64_t m_submission_sequence = 0u;

    /**
     * @return bool Whether every field is inside its valid domain
     */
    [[nodiscard]] constexpr bool isValid() const noexcept {
        return m_device_generation != 0u && m_submission_sequence != 0u;
    }

    /**
     * @param CompletionToken other Token to compare against
     * @return bool Whether both tokens share one device generation and queue
     */
    [[nodiscard]] constexpr bool isSameQueue(const CompletionToken& other) const noexcept {
        return m_device_generation == other.m_device_generation
            && m_queue_identifier == other.m_queue_identifier;
    }

    /**
     * @param CompletionToken other Token of the same device and queue domain
     * @return std::optional<std::int32_t> Negative, zero or positive ordering; nullopt when the
     *         tokens belong to different domains
     */
    [[nodiscard]] constexpr std::optional<std::int32_t> compareWithinQueue(
        const CompletionToken& other) const noexcept {
        if (!isSameQueue(other)) {
            return std::nullopt;
        }
        if (m_submission_sequence < other.m_submission_sequence) {
            return -1;
        }
        if (m_submission_sequence > other.m_submission_sequence) {
            return 1;
        }
        return 0;
    }

    friend constexpr bool operator==(const CompletionToken& leftToken,
                                     const CompletionToken& rightToken) noexcept {
        return leftToken.m_device_generation == rightToken.m_device_generation
            && leftToken.m_queue_identifier == rightToken.m_queue_identifier
            && leftToken.m_submission_sequence == rightToken.m_submission_sequence;
    }
};

} // namespace BarriEww::Rendering::Foundation
