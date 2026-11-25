package BarriEww.Core.Rendering.Execution;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish to Native requests.
 * One submittable group of tasks of a single live pass. Tasks inside a batch follow their stable
 * order keys; cross-batch order comes from the plan and explicit predecessors.
 */
public final class SubmissionBatchDescription {
    private final long m_submission_batch_identifier;
    private final long m_pass_identifier;
    private final int m_stable_order_index;
    private final List<Long> m_task_identifiers;
    private final List<Long> m_predecessor_batch_identifiers;
    private final List<Integer> m_resource_use_indices;
    private final boolean m_is_scope_only;

    /**
     * @param long submissionBatchIdentifier Batch identity; positive
     * @param long passIdentifier Owning live pass; positive
     * @param int stableOrderIndex Stable batch order; non-negative
     * @param List<Long> taskIdentifiers Tasks of this batch in stable order
     * @param List<Long> predecessorBatchIdentifiers Explicit predecessor batches
     * @param List<Integer> resourceUseIndices Union of the batch resource uses
     * @throws IllegalArgumentException When an identity, index or task list is invalid
     */
    public SubmissionBatchDescription(long submissionBatchIdentifier, long passIdentifier,
                                      int stableOrderIndex, List<Long> taskIdentifiers,
                                      List<Long> predecessorBatchIdentifiers,
                                      List<Integer> resourceUseIndices) {
        this(submissionBatchIdentifier, passIdentifier, stableOrderIndex, taskIdentifiers,
                predecessorBatchIdentifiers, resourceUseIndices, false);
    }

    /**
     * @param long submissionBatchIdentifier Batch identity; positive
     * @param long passIdentifier Owning live pass; positive
     * @param int stableOrderIndex Stable batch order; non-negative
     * @param List<Long> taskIdentifiers Tasks of this batch in stable order
     * @param List<Long> predecessorBatchIdentifiers Explicit predecessor batches
     * @param List<Integer> resourceUseIndices Union of the batch resource uses
     * @param boolean isScopeOnly Whether the batch's work is its rendering scope, not its tasks
     * @throws IllegalArgumentException When an identity, index or task list is invalid
     */
    public SubmissionBatchDescription(long submissionBatchIdentifier, long passIdentifier,
                                      int stableOrderIndex, List<Long> taskIdentifiers,
                                      List<Long> predecessorBatchIdentifiers,
                                      List<Integer> resourceUseIndices,
                                      boolean isScopeOnly) {
        if (submissionBatchIdentifier <= 0L || passIdentifier <= 0L) {
            throw new IllegalArgumentException("Batch and pass identities must be positive");
        }
        if (stableOrderIndex < 0) {
            throw new IllegalArgumentException(
                    "stableOrderIndex must not be negative: " + stableOrderIndex);
        }
        List<Long> copiedTaskIdentifiers = List.copyOf(
                Objects.requireNonNull(taskIdentifiers, "taskIdentifiers"));
        if (copiedTaskIdentifiers.isEmpty() && !isScopeOnly) {
            throw new IllegalArgumentException("A submission batch needs at least one task");
        }
        for (Long taskIdentifier : copiedTaskIdentifiers) {
            if (taskIdentifier == null || taskIdentifier <= 0L) {
                throw new IllegalArgumentException("Task identities must be positive");
            }
        }
        m_submission_batch_identifier = submissionBatchIdentifier;
        m_pass_identifier = passIdentifier;
        m_stable_order_index = stableOrderIndex;
        m_task_identifiers = copiedTaskIdentifiers;
        m_predecessor_batch_identifiers = List.copyOf(
                Objects.requireNonNull(predecessorBatchIdentifiers,
                        "predecessorBatchIdentifiers"));
        m_resource_use_indices = List.copyOf(
                Objects.requireNonNull(resourceUseIndices, "resourceUseIndices"));
        m_is_scope_only = isScopeOnly;
    }

    /**
     * @return boolean Whether the batch's work is its rendering scope rather than its tasks
     */
    public boolean isScopeOnly() {
        return m_is_scope_only;
    }

    /**
     * @return long Batch identity
     */
    public long getSubmissionBatchIdentifier() {
        return m_submission_batch_identifier;
    }

    /**
     * @return long Owning live pass
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return int Stable batch order
     */
    public int getStableOrderIndex() {
        return m_stable_order_index;
    }

    /**
     * @return List<Long> Immutable tasks of this batch
     */
    public List<Long> getTaskIdentifiers() {
        return m_task_identifiers;
    }

    /**
     * @return List<Long> Immutable explicit predecessor batches
     */
    public List<Long> getPredecessorBatchIdentifiers() {
        return m_predecessor_batch_identifiers;
    }

    /**
     * @return List<Integer> Immutable union of batch resource uses
     */
    public List<Integer> getResourceUseIndices() {
        return m_resource_use_indices;
    }
}
