package BarriEww.Core.Rendering.Execution;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; planned before submission.
 * Planned dependency between two submission batches of an earlier and a later execution. It is not
 * a completion proof and never substitutes a fake completion token.
 */
public final class ExecutionDependency {
    private final NativeExecutionTicket m_predecessor_ticket;
    private final long m_predecessor_submission_batch_identifier;
    private final long m_dependent_submission_batch_identifier;

    /**
     * @param NativeExecutionTicket predecessorTicket Ticket of the earlier execution
     * @param long predecessorSubmissionBatchIdentifier Batch in that execution; positive
     * @param long dependentSubmissionBatchIdentifier Batch in this execution; positive and different
     * @throws IllegalArgumentException When an identity is invalid
     */
    public ExecutionDependency(NativeExecutionTicket predecessorTicket,
                               long predecessorSubmissionBatchIdentifier,
                               long dependentSubmissionBatchIdentifier) {
        if (predecessorSubmissionBatchIdentifier <= 0L
                || dependentSubmissionBatchIdentifier <= 0L) {
            throw new IllegalArgumentException("Batch identities must be positive");
        }
        if (predecessorSubmissionBatchIdentifier == dependentSubmissionBatchIdentifier) {
            throw new IllegalArgumentException(
                    "A dependency needs two distinct batch identities");
        }
        m_predecessor_ticket = Objects.requireNonNull(predecessorTicket, "predecessorTicket");
        m_predecessor_submission_batch_identifier = predecessorSubmissionBatchIdentifier;
        m_dependent_submission_batch_identifier = dependentSubmissionBatchIdentifier;
    }

    /**
     * @return NativeExecutionTicket Ticket of the earlier execution
     */
    public NativeExecutionTicket getPredecessorTicket() {
        return m_predecessor_ticket;
    }

    /**
     * @return long Batch in that execution
     */
    public long getPredecessorSubmissionBatchIdentifier() {
        return m_predecessor_submission_batch_identifier;
    }

    /**
     * @return long Batch in this execution
     */
    public long getDependentSubmissionBatchIdentifier() {
        return m_dependent_submission_batch_identifier;
    }
}
