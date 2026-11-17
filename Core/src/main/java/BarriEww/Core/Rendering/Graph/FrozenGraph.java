package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.CanonicalResourceReference;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: Immutable value; safe to share with compilation and task building.
 * One frozen execution: the definition, every prepared pass, the resource collections completed by
 * providers and the logical resource snapshot they were validated against. It borrows the snapshot
 * and owns no GPU address.
 */
public final class FrozenGraph {
    private final ExecutionIdentity m_execution_identity;
    private final GraphDefinition m_graph_definition;
    private final List<PreparedPass> m_prepared_passes;
    private final List<ResourceNode> m_resource_nodes;
    private final LogicalResourceSnapshot m_resource_snapshot;
    private final long m_frozen_revision;

    FrozenGraph(ExecutionIdentity executionIdentity, GraphDefinition graphDefinition,
                List<PreparedPass> preparedPasses, List<ResourceNode> resourceNodes,
                LogicalResourceSnapshot resourceSnapshot, long frozenRevision)
            throws GraphValidationException {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_graph_definition = Objects.requireNonNull(graphDefinition, "graphDefinition");
        if (frozenRevision <= 0L) {
            throw new IllegalArgumentException(
                    "frozenRevision must be positive: " + frozenRevision);
        }
        m_resource_snapshot = Objects.requireNonNull(resourceSnapshot, "resourceSnapshot");
        if (!m_resource_snapshot.getExecutionIdentity().equals(m_execution_identity)) {
            throw validationFailure(RenderingErrorCode.STALE_HANDLE, 0L, "FrozenGraph",
                    "resource snapshot belongs to another execution");
        }
        m_prepared_passes = List.copyOf(
                Objects.requireNonNull(preparedPasses, "preparedPasses"));
        m_resource_nodes = List.copyOf(Objects.requireNonNull(resourceNodes, "resourceNodes"));
        m_frozen_revision = frozenRevision;
        requireDisjointScopeRanges();
    }

    /**
     * @return ExecutionIdentity Execution this graph was frozen for
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return GraphDefinition Definition this execution selected
     */
    public GraphDefinition getGraphDefinition() {
        return m_graph_definition;
    }

    /**
     * @return List<PreparedPass> Prepared passes in definition order
     */
    public List<PreparedPass> getPreparedPasses() {
        return m_prepared_passes;
    }

    /**
     * @return List<ResourceNode> Resource collections completed by their providers
     */
    public List<ResourceNode> getResourceNodes() {
        return m_resource_nodes;
    }

    /**
     * @return LogicalResourceSnapshot Borrowed snapshot this graph was validated against
     */
    public LogicalResourceSnapshot getResourceSnapshot() {
        return m_resource_snapshot;
    }

    /**
     * @return long Frozen preparation revision
     */
    public long getFrozenRevision() {
        return m_frozen_revision;
    }

    private void requireDisjointScopeRanges() throws GraphValidationException {
        for (PreparedPass preparedPass : m_prepared_passes) {
            List<PreparedRenderingScope> renderingScopes = preparedPass.getRenderingScopes();
            for (int firstIndex = 0; firstIndex < renderingScopes.size(); firstIndex++) {
                for (int secondIndex = firstIndex + 1; secondIndex < renderingScopes.size();
                     secondIndex++) {
                    requireDisjointScope(renderingScopes.get(firstIndex),
                            renderingScopes.get(secondIndex), preparedPass.getPassIdentifier());
                }
            }
        }
    }

    private void requireDisjointScope(PreparedRenderingScope firstScope,
                                      PreparedRenderingScope secondScope, long passIdentifier)
            throws GraphValidationException {
        PassAttachmentConfiguration firstConfiguration = firstScope.getAttachmentConfiguration();
        PassAttachmentConfiguration secondConfiguration = secondScope.getAttachmentConfiguration();
        if (overlaps(firstConfiguration, secondConfiguration)) {
            throw validationFailure(RenderingErrorCode.INVALID_RANGE, passIdentifier,
                    "FrozenGraph", "rendering scopes " + firstScope.getScopeIdentifier() + " and "
                            + secondScope.getScopeIdentifier() + " overlap");
        }
    }

    private boolean overlaps(PassAttachmentConfiguration firstConfiguration,
                             PassAttachmentConfiguration secondConfiguration)
            throws GraphValidationException {
        for (AttachmentConfiguration firstAttachment : firstConfiguration
                .getColorAttachments()) {
            if (overlapsAttachment(firstAttachment, secondConfiguration)) {
                return true;
            }
        }
        Optional<AttachmentConfiguration> firstDepthAttachment =
                firstConfiguration.getDepthStencilAttachment();
        if (firstDepthAttachment.isPresent()
                && overlapsAttachment(firstDepthAttachment.get(), secondConfiguration)) {
            return true;
        }
        return false;
    }

    private boolean overlapsAttachment(AttachmentConfiguration attachment,
                                       PassAttachmentConfiguration otherConfiguration)
            throws GraphValidationException {
        CanonicalResourceReference attachmentReference = canonicalizeAttachment(attachment);
        for (AttachmentConfiguration otherAttachment : otherConfiguration
                .getColorAttachments()) {
            if (attachmentReference.getRange()
                    .overlaps(canonicalizeAttachment(otherAttachment).getRange())) {
                return true;
            }
        }
        Optional<AttachmentConfiguration> otherDepthAttachment =
                otherConfiguration.getDepthStencilAttachment();
        if (otherDepthAttachment.isPresent() && attachmentReference.getRange()
                .overlaps(canonicalizeAttachment(otherDepthAttachment.get()).getRange())) {
            return true;
        }
        return false;
    }

    private CanonicalResourceReference canonicalizeAttachment(AttachmentConfiguration attachment)
            throws GraphValidationException {
        try {
            ResourceRange attachmentRange = attachment.getResourceReference().getRange();
            return m_resource_snapshot.canonicalize(
                    attachment.getResourceReference().getResourceHandle(), attachmentRange);
        } catch (RenderingOperationException renderingFailure) {
            throw new GraphValidationException(new RenderingFailure(
                    renderingFailure.getFailure().getErrorCode(), m_execution_identity, 0L,
                    renderingFailure.getFailure().getResourceHandle(), "FrozenGraph",
                    "scope attachment cannot be canonicalized: "
                            + renderingFailure.getFailure().getDetail(),
                    renderingFailure));
        }
    }

    private GraphValidationException validationFailure(RenderingErrorCode errorCode,
                                                       long passIdentifier,
                                                       String operationName, String detail) {
        return new GraphValidationException(new RenderingFailure(errorCode, m_execution_identity,
                passIdentifier, null, operationName, detail, null));
    }
}
