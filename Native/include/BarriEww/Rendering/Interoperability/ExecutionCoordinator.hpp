#pragma once

#include "BarriEww/Rendering/Foundation/CompletionToken.hpp"
#include "BarriEww/Rendering/Foundation/ExecutionIdentity.hpp"
#include "BarriEww/Rendering/Interoperability/PlanWindow.hpp"

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

namespace BarriEww::Rendering::Interoperability {

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Lifecycle of one accepted execution. The transition table is:
 *
 *   ACCEPTED  --record()--------> RECORDING --ok----> READY
 *   ACCEPTED|RECORDING --record() failure----------> FAILED(RECORDING_FAILED)
 *   READY     --submitReady()---> SUBMITTED (one receipt per batch)
 *   SUBMITTED --submit failure---------------------> FAILED(SUBMISSION_FAILED), earlier receipts kept
 *   SUBMITTED --poll(all complete)-> COMPLETED
 *   ACCEPTED|RECORDING|READY|SUBMITTED --cancel()--> CANCELLED (receipts kept)
 *   any non-terminal --markDeviceLost()-----------> FAILED(DEVICE_LOST)
 *   any state except RELEASED --release()-------> RELEASED (does not cancel GPU work)
 *
 * Every other transition is rejected; no state returns to an earlier one.
 */
enum class ExecutionState : std::uint8_t {
    ACCEPTED = 1,
    RECORDING = 2,
    READY = 3,
    SUBMITTED = 4,
    COMPLETED = 5,
    FAILED = 6,
    CANCELLED = 7,
    RELEASED = 8
};

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Why an execution left the success path.
 */
enum class ExecutionFailureReason : std::uint8_t {
    NONE = 0,
    RECORDING_FAILED = 1,
    SUBMISSION_FAILED = 2,
    DEVICE_LOST = 3
};

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One accepted batch receipt. Sequences are strictly increasing inside the ticket.
 */
struct SubmissionReceiptEntry {
    std::uint64_t m_receipt_sequence = 0u;
    std::uint64_t m_batch_identifier = 0u;
    Foundation::CompletionToken m_completion_token;
    Foundation::ExecutionIdentity m_execution_identity;
    PlanWindow m_use_window;
};

/**
 * @note ThreadSafety: Owned by one runtime and used on the owner thread; the owner serializes calls.
 * Seam of the actual GPU work: recording the batches and submitting them one by one. Tests inject a
 * fake backend to drive every transition and failure path without a GPU.
 */
class ExecutionBackend {
public:
    virtual ~ExecutionBackend() = default;

    /**
     * @return std::expected<void, std::string_view> Success, or the recording failure
     */
    [[nodiscard]] virtual std::expected<void, std::string_view> record() = 0;

    /**
     * @param std::uint64_t batchIdentifier Batch to submit
     * @param std::uint64_t receiptSequence Sequence the receipt of this batch will carry
     * @return std::expected<Foundation::CompletionToken, std::string_view> Completion token, or the
     *         submission failure
     */
    [[nodiscard]] virtual std::expected<Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) = 0;

    /**
     * @param Foundation::CompletionToken& completionToken Token to test
     * @return bool Whether the GPU work behind that token finished
     */
    [[nodiscard]] virtual bool isComplete(
        const Foundation::CompletionToken& completionToken) const = 0;

    /**
     * @note ThreadSafety: Owner thread, after record() succeeded.
     * Observation of the last recording: how many graphics pipelines the backend materialized from
     * the frame's material sections. Backends without pipelines report zero.
     *
     * @return std::size_t Number of materialized pipelines
     */
    [[nodiscard]] virtual std::size_t getMaterializedPipelineCount() const noexcept {
        return 0u;
    }

    /**
     * @note ThreadSafety: Owner thread, after record() succeeded.
     * Observation of the last recording: how many descriptor sets the backend materialized from the
     * frame's material sections. Backends without descriptor sets report zero.
     *
     * @return std::size_t Number of materialized descriptor sets
     */
    [[nodiscard]] virtual std::size_t getMaterializedBindingCount() const noexcept {
        return 0u;
    }
};

/**
 * @note ThreadSafety: Owner thread only; every method is serialized by the caller.
 * Submission state machine of one accepted execution. It owns no GPU object: recording,
 * submission and completion are delegated to the attached backend, so every transition and failure
 * path can be verified without a device. Receipts of already accepted batches survive a later
 * failure, matching the protocol rule that accepted facts are never retracted.
 */
class ExecutionCoordinator {
public:
    ExecutionCoordinator(std::uint64_t ticketToken, const Foundation::ExecutionIdentity& identity,
                         std::vector<std::uint64_t> batchIdentifiers,
                         ExecutionBackend& backend);

    /**
     * @note ThreadSafety: Call on the coordination thread while the ticket is alive.
     * The backend this execution records through, so a probe can read what it materialized.
     *
     * @return ExecutionBackend& Backend bound to this execution
     */
    [[nodiscard]] ExecutionBackend& getBackend() noexcept { return m_backend; }

    [[nodiscard]] std::expected<void, std::string_view> record();
    [[nodiscard]] std::expected<void, std::string_view> submitReady(
        std::uint64_t timeoutNanoseconds);
    void poll();

    /**
     * @return bool Whether this call moved a non-terminal execution to CANCELLED
     */
    bool cancel();

    /**
     * @return bool Whether this call moved a non-terminal execution to FAILED(DEVICE_LOST)
     */
    bool markDeviceLost();

    /**
     * @note ThreadSafety: Owner thread.
     * Releases the external owner reference. It never cancels GPU work; internal references keep
     * the execution alive until the last one disappears.
     *
     * @return bool Whether this call consumed the single owner reference
     */
    bool release();

    [[nodiscard]] ExecutionState getState() const noexcept;
    [[nodiscard]] ExecutionFailureReason getFailureReason() const noexcept;
    [[nodiscard]] std::uint64_t getTicketToken() const noexcept;
    [[nodiscard]] const std::vector<SubmissionReceiptEntry>& getReceipts() const noexcept;
    [[nodiscard]] std::uint64_t getLastReceiptSequence() const noexcept;
    [[nodiscard]] std::uint32_t getTotalBatchCount() const noexcept;
    [[nodiscard]] std::uint32_t getSubmittedBatchCount() const noexcept;

    /**
     * @return bool Whether the state is terminal (COMPLETED/FAILED/CANCELLED/RELEASED)
     */
    [[nodiscard]] bool isTerminal() const noexcept;

private:
    void fail(ExecutionFailureReason reason) noexcept;

    std::uint64_t m_ticket_token;
    Foundation::ExecutionIdentity m_identity;
    std::vector<std::uint64_t> m_batch_identifiers;
    ExecutionBackend& m_backend;
    std::vector<SubmissionReceiptEntry> m_receipts;
    ExecutionState m_state = ExecutionState::ACCEPTED;
    ExecutionFailureReason m_failure_reason = ExecutionFailureReason::NONE;
    std::uint32_t m_submitted_batch_count = 0u;
};

} // namespace BarriEww::Rendering::Interoperability
