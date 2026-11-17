package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Graph.ResourceNode;
import java.util.List;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Last resource collections confirmed by a successful compile for one graph. It is separate from
 * the definition structural revision, so providers can reuse stable member keys across frames.
 */
public final class GraphPreparationBaseline {
    private final long m_graph_identifier;
    private final long m_definition_revision;
    private final List<ResourceNode> m_resource_nodes;

    /**
     * @param long graphIdentifier Graph identity; positive
     * @param long definitionRevision Revision compiled successfully; positive
     * @param List<ResourceNode> resourceNodes Confirmed collections after providers ran
     * @throws IllegalArgumentException When an identity is not positive
     */
    public GraphPreparationBaseline(long graphIdentifier, long definitionRevision,
                                    List<ResourceNode> resourceNodes) {
        if (graphIdentifier <= 0L || definitionRevision <= 0L) {
            throw new IllegalArgumentException(
                    "Graph identity and definition revision must be positive");
        }
        m_graph_identifier = graphIdentifier;
        m_definition_revision = definitionRevision;
        m_resource_nodes = List.copyOf(
                java.util.Objects.requireNonNull(resourceNodes, "resourceNodes"));
    }

    /**
     * @return long Graph identity
     */
    public long getGraphIdentifier() {
        return m_graph_identifier;
    }

    /**
     * @return long Definition revision compiled successfully
     */
    public long getDefinitionRevision() {
        return m_definition_revision;
    }

    /**
     * @return List<ResourceNode> Immutable confirmed collections
     */
    public List<ResourceNode> getResourceNodes() {
        return m_resource_nodes;
    }
}
