package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable snapshot of native progress; Core reconciles receipts idempotently
 * by receipt sequence.
 * Everything one native query reported about an execution. Cancellation and device loss are never
 * converted into completion.
 */
public final class ExecutionProgress {
    private final ExecutionIdentity m_execution_identity;
    private final ExecutionState m_execution_state;
    private final int m_recorded_task_count;
    private final int m_terminal_task_count;
    private final int m_total_task_count;
    private final List<SubmissionReceipt> m_submission_receipts;
    private final long m_last_receipt_sequence;
    private final RenderingFailure m_failure;
    private final boolean m_has_unsubmitted_work;
    private final boolean m_has_pending_device_work;
    private final PresentationOutcome m_presentation_outcome;

    /**
     * @param ExecutionIdentity executionIdentity Execution the progress belongs to
     * @param ExecutionState executionState Native-visible state
     * @param int recordedTaskCount Recorded tasks; non-negative
     * @param int terminalTaskCount Terminal tasks; non-negative
     * @param int totalTaskCount Total tasks; non-negative
     * @param List<SubmissionReceipt> submissionReceipts Receipts observed so far
     * @param long lastReceiptSequence Highest receipt sequence; non-negative
     * @param RenderingFailure failure First failure, or null
     * @param boolean hasUnsubmittedWork Whether recorded work is not submitted yet
     * @param boolean hasPendingDeviceWork Whether submitted device work is not complete
     * @param PresentationOutcome presentationOutcome Latest presentation outcome, or null
     * @throws IllegalArgumentException When a count or sequence is negative
     */
    public ExecutionProgress(ExecutionIdentity executionIdentity, ExecutionState executionState,
                             int recordedTaskCount, int terminalTaskCount, int totalTaskCount,
                             List<SubmissionReceipt> submissionReceipts,
                             long lastReceiptSequence, RenderingFailure failure,
                             boolean hasUnsubmittedWork, boolean hasPendingDeviceWork,
                             PresentationOutcome presentationOutcome) {
        if (recordedTaskCount < 0 || terminalTaskCount < 0 || totalTaskCount < 0
                || lastReceiptSequence < 0L) {
            throw new IllegalArgumentException(
                    "Progress counts and receipt sequence must not be negative");
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_execution_state = Objects.requireNonNull(executionState, "executionState");
        m_recorded_task_count = recordedTaskCount;
        m_terminal_task_count = terminalTaskCount;
        m_total_task_count = totalTaskCount;
        m_submission_receipts = List.copyOf(
                Objects.requireNonNull(submissionReceipts, "submissionReceipts"));
        m_last_receipt_sequence = lastReceiptSequence;
        m_failure = failure;
        m_has_unsubmitted_work = hasUnsubmittedWork;
        m_has_pending_device_work = hasPendingDeviceWork;
        m_presentation_outcome = presentationOutcome;
    }

    /**
     * @return ExecutionIdentity Execution the progress belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return ExecutionState Native-visible state
     */
    public ExecutionState getExecutionState() {
        return m_execution_state;
    }

    /**
     * @return int Recorded tasks
     */
    public int getRecordedTaskCount() {
        return m_recorded_task_count;
    }

    /**
     * @return int Terminal tasks
     */
    public int getTerminalTaskCount() {
        return m_terminal_task_count;
    }

    /**
     * @return int Total tasks
     */
    public int getTotalTaskCount() {
        return m_total_task_count;
    }

    /**
     * @return List<SubmissionReceipt> Immutable receipts observed so far
     */
    public List<SubmissionReceipt> getSubmissionReceipts() {
        return m_submission_receipts;
    }

    /**
     * @return long Highest receipt sequence
     */
    public long getLastReceiptSequence() {
        return m_last_receipt_sequence;
    }

    /**
     * @return RenderingFailure First failure, or null
     */
    public RenderingFailure getFailure() {
        return m_failure;
    }

    /**
     * @return boolean Whether recorded work is not submitted yet
     */
    public boolean hasUnsubmittedWork() {
        return m_has_unsubmitted_work;
    }

    /**
     * @return boolean Whether submitted device work is not complete
     */
    public boolean hasPendingDeviceWork() {
        return m_has_pending_device_work;
    }

    /**
     * @return PresentationOutcome Latest presentation outcome, or null
     */
    public PresentationOutcome getPresentationOutcome() {
        return m_presentation_outcome;
    }

    /**
     * @return boolean Whether recording reached a terminal task state
     */
    public boolean isRecordingTerminal() {
        return m_total_task_count > 0 && m_terminal_task_count >= m_total_task_count;
    }

    /**
     * @return boolean Whether the native side explicitly completed this execution
     */
    public boolean isDeviceComplete() {
        return m_execution_state == ExecutionState.COMPLETED && !m_has_pending_device_work;
    }
}
