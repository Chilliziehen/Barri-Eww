package BarriEww.Core.Rendering.Foundation;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Identity of one graph execution. It deliberately carries no swapchain image or history slot,
 * so the same definition can be re-executed without changing its business identity.
 */
public final class ExecutionIdentity {
    private final long m_graph_identifier;
    private final long m_definition_revision;
    private final long m_execution_sequence;
    private final long m_view_identifier;

    /**
     * @param long graphIdentifier Stable graph identity; must be positive
     * @param long definitionRevision Revision of the definition used by this execution
     * @param long executionSequence Non-repeating execution number inside one runtime
     * @param long viewIdentifier Camera or view identity; zero only for view-independent work
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public ExecutionIdentity(long graphIdentifier, long definitionRevision,
                             long executionSequence, long viewIdentifier) {
        if (graphIdentifier <= 0L || definitionRevision <= 0L || executionSequence <= 0L
                || viewIdentifier < 0L) {
            throw new IllegalArgumentException("Invalid execution identity: graph="
                    + graphIdentifier + ", revision=" + definitionRevision + ", sequence="
                    + executionSequence + ", view=" + viewIdentifier);
        }
        m_graph_identifier = graphIdentifier;
        m_definition_revision = definitionRevision;
        m_execution_sequence = executionSequence;
        m_view_identifier = viewIdentifier;
    }

    /**
     * @return long Stable graph identity
     */
    public long getGraphIdentifier() {
        return m_graph_identifier;
    }

    /**
     * @return long Definition revision selected for this execution
     */
    public long getDefinitionRevision() {
        return m_definition_revision;
    }

    /**
     * @return long Non-repeating execution sequence inside the runtime
     */
    public long getExecutionSequence() {
        return m_execution_sequence;
    }

    /**
     * @return long View identity; zero means no view
     */
    public long getViewIdentifier() {
        return m_view_identifier;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ExecutionIdentity otherIdentity)) {
            return false;
        }
        return m_graph_identifier == otherIdentity.m_graph_identifier
                && m_definition_revision == otherIdentity.m_definition_revision
                && m_execution_sequence == otherIdentity.m_execution_sequence
                && m_view_identifier == otherIdentity.m_view_identifier;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_graph_identifier, m_definition_revision, m_execution_sequence,
                m_view_identifier);
    }

    @Override
    public String toString() {
        return "ExecutionIdentity[graph=" + m_graph_identifier + ", revision="
                + m_definition_revision + ", sequence=" + m_execution_sequence + ", view="
                + m_view_identifier + "]";
    }
}
