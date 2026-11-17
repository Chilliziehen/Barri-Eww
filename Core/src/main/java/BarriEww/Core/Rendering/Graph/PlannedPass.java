package BarriEww.Core.Rendering.Graph;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a frame plan.
 * One live pass in the plan: its definition order, its execution order and its live predecessors.
 * It is not a command buffer and not a submission.
 */
public final class PlannedPass {
    private final long m_pass_identifier;
    private final int m_stable_order_index;
    private final int m_execution_order_index;
    private final PassExecutionDomain m_execution_domain;
    private final PreparedPass m_prepared_pass;
    private final List<Long> m_incoming_pass_identifiers;

    /**
     * @param long passIdentifier Live pass identity; positive
     * @param int stableOrderIndex Definition order; non-negative
     * @param int executionOrderIndex Topological order of this compile; non-negative
     * @param PassExecutionDomain executionDomain Logical work kind
     * @param PreparedPass preparedPass Frozen prepared pass
     * @param List<Long> incomingPassIdentifiers Live predecessors, without self or duplicates
     * @throws IllegalArgumentException When an index is negative or a predecessor is invalid
     */
    public PlannedPass(long passIdentifier, int stableOrderIndex, int executionOrderIndex,
                       PassExecutionDomain executionDomain, PreparedPass preparedPass,
                       List<Long> incomingPassIdentifiers) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "passIdentifier must be positive: " + passIdentifier);
        }
        if (stableOrderIndex < 0 || executionOrderIndex < 0) {
            throw new IllegalArgumentException("Plan order indices must not be negative");
        }
        List<Long> copiedPredecessors = List.copyOf(
                Objects.requireNonNull(incomingPassIdentifiers, "incomingPassIdentifiers"));
        if (copiedPredecessors.contains(passIdentifier)
                || copiedPredecessors.size() != copiedPredecessors.stream().distinct().count()) {
            throw new IllegalArgumentException(
                    "Incoming predecessors must be unique and exclude the pass itself");
        }
        m_pass_identifier = passIdentifier;
        m_stable_order_index = stableOrderIndex;
        m_execution_order_index = executionOrderIndex;
        m_execution_domain = Objects.requireNonNull(executionDomain, "executionDomain");
        m_prepared_pass = Objects.requireNonNull(preparedPass, "preparedPass");
        m_incoming_pass_identifiers = copiedPredecessors;
    }

    /**
     * @return long Live pass identity
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return int Definition order
     */
    public int getStableOrderIndex() {
        return m_stable_order_index;
    }

    /**
     * @return int Topological order of this compile
     */
    public int getExecutionOrderIndex() {
        return m_execution_order_index;
    }

    /**
     * @return PassExecutionDomain Logical work kind
     */
    public PassExecutionDomain getExecutionDomain() {
        return m_execution_domain;
    }

    /**
     * @return PreparedPass Frozen prepared pass
     */
    public PreparedPass getPreparedPass() {
        return m_prepared_pass;
    }

    /**
     * @return List<Long> Immutable live predecessors
     */
    public List<Long> getIncomingPassIdentifiers() {
        return m_incoming_pass_identifiers;
    }
}
