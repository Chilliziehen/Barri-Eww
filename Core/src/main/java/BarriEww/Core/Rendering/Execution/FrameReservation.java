package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread only; consumed when scene capture starts.
 * Budget and identity reservation taken before scene capture. Cancelling it removes the map entry
 * but never rolls back the issued execution identity.
 */
final class FrameReservation {
    private final ExecutionIdentity m_execution_identity;
    private final GraphDefinition m_graph_definition;
    private final int m_replan_attempt_count;

    FrameReservation(ExecutionIdentity executionIdentity, GraphDefinition graphDefinition,
                     int replanAttemptCount) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_graph_definition = Objects.requireNonNull(graphDefinition, "graphDefinition");
        if (executionIdentity.getGraphIdentifier() != graphDefinition.getGraphIdentifier()
                || executionIdentity.getDefinitionRevision()
                        != graphDefinition.getDefinitionRevision()) {
            throw new IllegalArgumentException(
                    "Execution identity does not match the definition");
        }
        if (replanAttemptCount < 0) {
            throw new IllegalArgumentException(
                    "replanAttemptCount must not be negative: " + replanAttemptCount);
        }
        m_replan_attempt_count = replanAttemptCount;
    }

    ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    GraphDefinition getGraphDefinition() {
        return m_graph_definition;
    }

    int getReplanAttemptCount() {
        return m_replan_attempt_count;
    }
}
