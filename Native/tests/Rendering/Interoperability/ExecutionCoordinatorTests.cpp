#include "BarriEww/Rendering/Interoperability/ExecutionCoordinator.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <expected>
#include <string_view>
#include <vector>

using namespace BarriEww::Rendering;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeExecutionBackend final : public ExecutionBackend {
public:
    enum class FailurePoint : std::uint8_t {
        NONE = 0,
        RECORD = 1,
        SUBMIT_FIRST = 2,
        SUBMIT_SECOND = 3
    };

    explicit FakeExecutionBackend(FailurePoint failurePoint = FailurePoint::NONE)
        : m_failure_point(failurePoint) {
    }

    std::expected<void, std::string_view> record() override {
        ++m_record_count;
        if (m_failure_point == FailurePoint::RECORD) {
            return std::unexpected("fake record failure");
        }
        return std::expected<void, std::string_view>{};
    }

    std::expected<Foundation::CompletionToken, std::string_view> submit(
        std::uint64_t batchIdentifier, std::uint64_t receiptSequence) override {
        ++m_submit_count;
        m_submitted_batches.push_back(batchIdentifier);
        const bool shouldFail = (m_failure_point == FailurePoint::SUBMIT_FIRST
                                     && receiptSequence == 1u)
            || (m_failure_point == FailurePoint::SUBMIT_SECOND && receiptSequence == 2u);
        if (shouldFail) {
            return std::unexpected("fake submit failure");
        }
        Foundation::CompletionToken token;
        token.m_device_generation = 7u;
        token.m_queue_identifier = 1u;
        token.m_submission_sequence = receiptSequence;
        return token;
    }

    bool isComplete(const Foundation::CompletionToken& completionToken) const override {
        for (const std::uint64_t completedSequence : m_completed_sequences) {
            if (completionToken.m_submission_sequence == completedSequence) {
                return true;
            }
        }
        return false;
    }

    std::uint32_t m_record_count = 0u;
    std::uint32_t m_submit_count = 0u;
    std::vector<std::uint64_t> m_submitted_batches;
    std::vector<std::uint64_t> m_completed_sequences;

private:
    FailurePoint m_failure_point;
};

Foundation::ExecutionIdentity makeIdentity() {
    Foundation::ExecutionIdentity identity;
    identity.m_graph_identifier = 11u;
    identity.m_definition_revision = 12u;
    identity.m_execution_sequence = 13u;
    identity.m_view_identifier = 14u;
    return identity;
}

} // namespace

TEST_CASE("Execution coordinator runs the happy path and completes when tokens finish") {
    FakeExecutionBackend backend;
    ExecutionCoordinator coordinator(900u, makeIdentity(), {100u, 101u}, backend);
    REQUIRE(coordinator.getState() == ExecutionState::ACCEPTED);
    REQUIRE(coordinator.getTotalBatchCount() == 2u);

    REQUIRE(coordinator.record().has_value());
    REQUIRE(coordinator.getState() == ExecutionState::READY);
    REQUIRE(coordinator.submitReady(1000u).has_value());
    REQUIRE(coordinator.getState() == ExecutionState::SUBMITTED);
    REQUIRE(coordinator.getSubmittedBatchCount() == 2u);
    REQUIRE(coordinator.getLastReceiptSequence() == 2u);
    REQUIRE(coordinator.getReceipts()[0].m_batch_identifier == 100u);
    REQUIRE(coordinator.getReceipts()[0].m_receipt_sequence == 1u);
    REQUIRE(coordinator.getReceipts()[0].m_completion_token.m_submission_sequence == 1u);
    REQUIRE(coordinator.getReceipts()[1].m_batch_identifier == 101u);
    REQUIRE(coordinator.getReceipts()[1].m_execution_identity.m_graph_identifier == 11u);

    coordinator.poll();
    REQUIRE(coordinator.getState() == ExecutionState::SUBMITTED);
    backend.m_completed_sequences.push_back(1u);
    coordinator.poll();
    REQUIRE(coordinator.getState() == ExecutionState::SUBMITTED);
    backend.m_completed_sequences.push_back(2u);
    coordinator.poll();
    REQUIRE(coordinator.getState() == ExecutionState::COMPLETED);
    REQUIRE(coordinator.getFailureReason() == ExecutionFailureReason::NONE);
    REQUIRE(coordinator.release());
    REQUIRE(coordinator.getState() == ExecutionState::RELEASED);
    REQUIRE_FALSE(coordinator.release());
}

TEST_CASE("Execution coordinator rejects out of order transitions") {
    FakeExecutionBackend backend;
    ExecutionCoordinator coordinator(900u, makeIdentity(), {100u}, backend);

    REQUIRE_FALSE(coordinator.submitReady(1000u).has_value());
    REQUIRE(coordinator.getState() == ExecutionState::ACCEPTED);
    REQUIRE(coordinator.record().has_value());
    REQUIRE_FALSE(coordinator.record().has_value());
    REQUIRE_FALSE(coordinator.submitReady(0u).has_value());
    REQUIRE(coordinator.submitReady(1000u).has_value());
    REQUIRE_FALSE(coordinator.submitReady(1000u).has_value());
    REQUIRE(coordinator.release());
    REQUIRE_FALSE(coordinator.cancel());
    REQUIRE_FALSE(coordinator.markDeviceLost());
}

TEST_CASE("Execution coordinator records the recording failure") {
    FakeExecutionBackend backend(FakeExecutionBackend::FailurePoint::RECORD);
    ExecutionCoordinator coordinator(900u, makeIdentity(), {100u}, backend);

    REQUIRE_FALSE(coordinator.record().has_value());
    REQUIRE(coordinator.getState() == ExecutionState::FAILED);
    REQUIRE(coordinator.getFailureReason() == ExecutionFailureReason::RECORDING_FAILED);
    REQUIRE(coordinator.getReceipts().empty());
    REQUIRE_FALSE(coordinator.submitReady(1000u).has_value());
}

TEST_CASE("Execution coordinator keeps accepted receipts when a later submission fails") {
    FakeExecutionBackend backend(FakeExecutionBackend::FailurePoint::SUBMIT_SECOND);
    ExecutionCoordinator coordinator(900u, makeIdentity(), {100u, 101u}, backend);
    REQUIRE(coordinator.record().has_value());

    REQUIRE_FALSE(coordinator.submitReady(1000u).has_value());

    REQUIRE(coordinator.getState() == ExecutionState::FAILED);
    REQUIRE(coordinator.getFailureReason() == ExecutionFailureReason::SUBMISSION_FAILED);
    REQUIRE(coordinator.getReceipts().size() == 1u);
    REQUIRE(coordinator.getReceipts()[0].m_batch_identifier == 100u);
    REQUIRE(coordinator.getLastReceiptSequence() == 1u);
}

TEST_CASE("Execution coordinator fails the first submission without receipts") {
    FakeExecutionBackend backend(FakeExecutionBackend::FailurePoint::SUBMIT_FIRST);
    ExecutionCoordinator coordinator(900u, makeIdentity(), {100u}, backend);
    REQUIRE(coordinator.record().has_value());

    REQUIRE_FALSE(coordinator.submitReady(1000u).has_value());

    REQUIRE(coordinator.getState() == ExecutionState::FAILED);
    REQUIRE(coordinator.getReceipts().empty());
}

TEST_CASE("Cancellation and device loss keep receipts but stop completion") {
    SECTION("cancel after submission") {
        FakeExecutionBackend backend;
        ExecutionCoordinator coordinator(900u, makeIdentity(), {100u, 101u}, backend);
        REQUIRE(coordinator.record().has_value());
        REQUIRE(coordinator.submitReady(1000u).has_value());
        backend.m_completed_sequences = {1u, 2u};

        REQUIRE(coordinator.cancel());
        REQUIRE(coordinator.getState() == ExecutionState::CANCELLED);
        coordinator.poll();
        REQUIRE(coordinator.getState() == ExecutionState::CANCELLED);
        REQUIRE(coordinator.getReceipts().size() == 2u);
    }
    SECTION("device lost after submission") {
        FakeExecutionBackend backend;
        ExecutionCoordinator coordinator(900u, makeIdentity(), {100u}, backend);
        REQUIRE(coordinator.record().has_value());
        REQUIRE(coordinator.submitReady(1000u).has_value());
        backend.m_completed_sequences = {1u};

        REQUIRE(coordinator.markDeviceLost());
        REQUIRE(coordinator.getState() == ExecutionState::FAILED);
        REQUIRE(coordinator.getFailureReason() == ExecutionFailureReason::DEVICE_LOST);
        coordinator.poll();
        REQUIRE(coordinator.getState() == ExecutionState::FAILED);
        REQUIRE(coordinator.getReceipts().size() == 1u);
    }
    SECTION("cancel before recording") {
        FakeExecutionBackend backend;
        ExecutionCoordinator coordinator(900u, makeIdentity(), {100u}, backend);
        REQUIRE(coordinator.cancel());
        REQUIRE(coordinator.getState() == ExecutionState::CANCELLED);
        REQUIRE_FALSE(coordinator.record().has_value());
        REQUIRE(backend.m_record_count == 0u);
    }
}
