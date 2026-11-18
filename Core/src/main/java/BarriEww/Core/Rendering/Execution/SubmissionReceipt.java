package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value produced only by an accepted submission.
 * Evidence that the driver accepted one submission batch. Core reconciles by runtime generation and
 * receipt sequence; it never constructs a receipt as proof of success itself.
 */
public final class SubmissionReceipt {
    private final ExecutionIdentity m_execution_identity;
    private final long m_receipt_sequence;
    private final long m_submission_batch_identifier;
    private final CompletionToken m_completion_token;
    private final List<SubmissionResourceUse> m_resource_uses;

    /**
     * @param ExecutionIdentity executionIdentity Execution the submission belongs to
     * @param long receiptSequence Runtime-monotonic receipt sequence; positive
     * @param long submissionBatchIdentifier Accepted batch; positive
     * @param CompletionToken completionToken Real accepted completion token
     * @param List<SubmissionResourceUse> resourceUses Actual submitted uses
     * @throws IllegalArgumentException When a sequence or batch identity is not positive
     */
    public SubmissionReceipt(ExecutionIdentity executionIdentity, long receiptSequence,
                             long submissionBatchIdentifier, CompletionToken completionToken,
                             List<SubmissionResourceUse> resourceUses) {
        if (receiptSequence <= 0L || submissionBatchIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Receipt sequence and batch identity must be positive");
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_receipt_sequence = receiptSequence;
        m_submission_batch_identifier = submissionBatchIdentifier;
        m_completion_token = Objects.requireNonNull(completionToken, "completionToken");
        m_resource_uses = List.copyOf(Objects.requireNonNull(resourceUses, "resourceUses"));
    }

    /**
     * @return ExecutionIdentity Execution the submission belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Runtime-monotonic receipt sequence
     */
    public long getReceiptSequence() {
        return m_receipt_sequence;
    }

    /**
     * @return long Accepted batch identity
     */
    public long getSubmissionBatchIdentifier() {
        return m_submission_batch_identifier;
    }

    /**
     * @return CompletionToken Real accepted completion token
     */
    public CompletionToken getCompletionToken() {
        return m_completion_token;
    }

    /**
     * @return List<SubmissionResourceUse> Immutable actual uses
     */
    public List<SubmissionResourceUse> getResourceUses() {
        return m_resource_uses;
    }
}
