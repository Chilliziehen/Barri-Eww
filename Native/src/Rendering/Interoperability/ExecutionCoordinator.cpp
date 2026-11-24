#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"

#include <utility>

namespace BarriEww::Rendering::Interoperability {

ExecutionCoordinator::ExecutionCoordinator(
    std::uint64_t ticketToken, const Foundation::ExecutionIdentity& identity,
    std::vector<std::uint64_t> batchIdentifiers, ExecutionBackend& backend)
    : m_ticket_token(ticketToken),
      m_identity(identity),
      m_batch_identifiers(std::move(batchIdentifiers)),
      m_backend(backend) {
}

std::expected<void, std::string_view> ExecutionCoordinator::record() {
    if (m_state != ExecutionState::ACCEPTED) {
        return std::unexpected("record requires the accepted state");
    }
    m_state = ExecutionState::RECORDING;
    const auto recordResult = m_backend.record();
    if (!recordResult.has_value()) {
        fail(ExecutionFailureReason::RECORDING_FAILED);
        return std::unexpected(recordResult.error());
    }
    m_state = ExecutionState::READY;
    return std::expected<void, std::string_view>{};
}

std::expected<void, std::string_view> ExecutionCoordinator::submitReady(
    std::uint64_t timeoutNanoseconds) {
    if (timeoutNanoseconds == 0u) {
        return std::unexpected("submit needs a positive wait budget");
    }
    if (m_state != ExecutionState::READY) {
        return std::unexpected("submit requires the ready state");
    }
    m_state = ExecutionState::SUBMITTED;
    for (; m_submitted_batch_count < m_batch_identifiers.size(); ++m_submitted_batch_count) {
        const std::uint64_t batchIdentifier = m_batch_identifiers[m_submitted_batch_count];
        const std::uint64_t receiptSequence = m_receipts.size() + 1u;
        const auto submitted = m_backend.submit(batchIdentifier, receiptSequence);
        if (!submitted.has_value()) {
            fail(ExecutionFailureReason::SUBMISSION_FAILED);
            return std::unexpected(submitted.error());
        }
        SubmissionReceiptEntry receipt;
        receipt.m_receipt_sequence = receiptSequence;
        receipt.m_batch_identifier = batchIdentifier;
        receipt.m_completion_token = submitted.value();
        receipt.m_execution_identity = m_identity;
        m_receipts.push_back(receipt);
    }
    return std::expected<void, std::string_view>{};
}

void ExecutionCoordinator::poll() {
    if (m_state != ExecutionState::SUBMITTED) {
        return;
    }
    for (const SubmissionReceiptEntry& receipt : m_receipts) {
        if (!m_backend.isComplete(receipt.m_completion_token)) {
            return;
        }
    }
    if (m_receipts.size() == m_batch_identifiers.size()) {
        m_state = ExecutionState::COMPLETED;
    }
}

bool ExecutionCoordinator::cancel() {
    if (isTerminal()) {
        return false;
    }
    m_state = ExecutionState::CANCELLED;
    return true;
}

bool ExecutionCoordinator::markDeviceLost() {
    if (isTerminal()) {
        return false;
    }
    fail(ExecutionFailureReason::DEVICE_LOST);
    return true;
}

bool ExecutionCoordinator::release() {
    if (m_state == ExecutionState::RELEASED) {
        return false;
    }
    m_state = ExecutionState::RELEASED;
    return true;
}

ExecutionState ExecutionCoordinator::getState() const noexcept {
    return m_state;
}

ExecutionFailureReason ExecutionCoordinator::getFailureReason() const noexcept {
    return m_failure_reason;
}

std::uint64_t ExecutionCoordinator::getTicketToken() const noexcept {
    return m_ticket_token;
}

const std::vector<SubmissionReceiptEntry>& ExecutionCoordinator::getReceipts() const noexcept {
    return m_receipts;
}

std::uint64_t ExecutionCoordinator::getLastReceiptSequence() const noexcept {
    return m_receipts.empty() ? 0u : m_receipts.back().m_receipt_sequence;
}

std::uint32_t ExecutionCoordinator::getTotalBatchCount() const noexcept {
    return static_cast<std::uint32_t>(m_batch_identifiers.size());
}

std::uint32_t ExecutionCoordinator::getSubmittedBatchCount() const noexcept {
    return static_cast<std::uint32_t>(m_receipts.size());
}

bool ExecutionCoordinator::isTerminal() const noexcept {
    return m_state == ExecutionState::COMPLETED || m_state == ExecutionState::FAILED
        || m_state == ExecutionState::CANCELLED || m_state == ExecutionState::RELEASED;
}

void ExecutionCoordinator::fail(ExecutionFailureReason reason) noexcept {
    m_state = ExecutionState::FAILED;
    m_failure_reason = reason;
}

} // namespace BarriEww::Rendering::Interoperability
