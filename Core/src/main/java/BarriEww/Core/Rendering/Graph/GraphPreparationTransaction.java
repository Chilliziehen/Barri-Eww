package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Coordination-thread only. Editors and results belong to the thread that
 * constructed the transaction; no parallel preparation baseline exists.
 * Owns the per-execution preparation state of one graph: open pass editors, resource collection
 * candidates and the frozen result. Candidates are discarded on abort; issued identities stay
 * consumed.
 */
public final class GraphPreparationTransaction implements AutoCloseable {
    private final ExecutionIdentity m_execution_identity;
    private final GraphDefinition m_definition;
    private final RenderingLimits m_limits;
    private final Thread m_owner_thread;
    private final long m_transaction_identifier;
    private final GraphIdentityAllocator m_identity_allocator;
    private final LinkedHashMap<Long, ResourceNode> m_resource_nodes = new LinkedHashMap<>();
    private final LinkedHashMap<Long, PreparedPass> m_prepared_passes = new LinkedHashMap<>();
    private final Set<Long> m_open_editors = new HashSet<>();
    private boolean m_is_frozen;
    private boolean m_is_closed;

    /**
     * @param ExecutionIdentity executionIdentity Execution this preparation belongs to
     * @param GraphDefinition definition Definition being prepared
     * @param List<ResourceNode> publishedResourceNodes Collections copied from the last published
     *        definition revision
     * @param RenderingLimits limits Per-execution budgets
     * @param long transactionIdentifier Coordinator-private transaction identity; positive
     * @param GraphIdentityAllocator identityAllocator Engine-wide identity allocator
     * @throws GraphValidationException When a published collection contradicts the definition
     */
    public GraphPreparationTransaction(ExecutionIdentity executionIdentity,
                                       GraphDefinition definition,
                                       List<ResourceNode> publishedResourceNodes,
                                       RenderingLimits limits, long transactionIdentifier,
                                       GraphIdentityAllocator identityAllocator)
            throws GraphValidationException {
        if (transactionIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "transactionIdentifier must be positive: " + transactionIdentifier);
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_definition = Objects.requireNonNull(definition, "definition");
        m_limits = Objects.requireNonNull(limits, "limits");
        m_identity_allocator = Objects.requireNonNull(identityAllocator, "identityAllocator");
        m_transaction_identifier = transactionIdentifier;
        m_owner_thread = Thread.currentThread();
        Set<Long> definitionNodeIdentifiers = new HashSet<>();
        for (ResourceNode definitionNode : definition.getResourceNodes()) {
            definitionNodeIdentifiers.add(definitionNode.getResourceNodeIdentifier());
            m_resource_nodes.put(definitionNode.getResourceNodeIdentifier(), definitionNode);
        }
        for (ResourceNode publishedNode : publishedResourceNodes) {
            if (!definitionNodeIdentifiers.contains(publishedNode.getResourceNodeIdentifier())) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "constructor",
                        "published collection is not part of the definition");
            }
            m_resource_nodes.put(publishedNode.getResourceNodeIdentifier(), publishedNode);
        }
    }

    /**
     * @param long passIdentifier Pass to prepare; must exist in the definition
     * @return RenderingDescriptionEditor Editor owned by this transaction
     * @throws GraphValidationException When the pass is unknown, already open or already finished
     */
    public RenderingDescriptionEditor openPassEditor(long passIdentifier)
            throws GraphValidationException {
        requireOwnership();
        if (m_is_frozen || m_is_closed) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, "openPassEditor",
                    "transaction is already frozen or closed");
        }
        if (!passIdentifiers().contains(passIdentifier)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, "openPassEditor",
                    "pass is not part of the definition");
        }
        if (m_open_editors.contains(passIdentifier)
                || m_prepared_passes.containsKey(passIdentifier)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, "openPassEditor",
                    "pass already has an editor or a prepared result");
        }
        RenderPassNode passNode = definitionPass(passIdentifier);
        m_open_editors.add(passIdentifier);
        return new RenderingDescriptionEditor(this, passNode);
    }

    /**
     * @param long passIdentifier Pass whose result is validated
     * @param PreparedPass preparedPass Result returned by the editor
     * @throws GraphValidationException When the result is null, from another transaction, or not
     *         the accepted instance
     */
    public void validatePreparedResult(long passIdentifier, PreparedPass preparedPass)
            throws GraphValidationException {
        requireOwnership();
        if (preparedPass == null || m_prepared_passes.get(passIdentifier) != preparedPass) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                    "validatePreparedResult", "prepared pass is not the accepted instance");
        }
    }

    /**
     * @param LogicalResourceSnapshot resourceSnapshot Snapshot of the same execution
     * @return FrozenGraph Immutable frozen graph
     * @throws GraphValidationException When a pass is unfinished or any scope is invalid
     */
    public FrozenGraph freeze(LogicalResourceSnapshot resourceSnapshot)
            throws GraphValidationException {
        requireOwnership();
        if (m_is_frozen || m_is_closed) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "freeze",
                    "transaction is already frozen or closed");
        }
        if (!m_open_editors.isEmpty()) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, 0L, "freeze",
                    "an editor is still open");
        }
        List<PreparedPass> orderedPasses = new java.util.ArrayList<>();
        for (RenderPassNode passNode : m_definition.getPassNodes()) {
            PreparedPass preparedPass = m_prepared_passes.get(passNode.getPassIdentifier());
            if (preparedPass == null) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, passNode.getPassIdentifier(),
                        "freeze", "pass has no prepared result");
            }
            orderedPasses.add(preparedPass);
        }
        List<ResourceNode> orderedNodes = new java.util.ArrayList<>(m_resource_nodes.values());
        long frozenRevision = m_identity_allocator.allocateIdentifier();
        FrozenGraph frozenGraph = new FrozenGraph(m_execution_identity, m_definition,
                orderedPasses, orderedNodes, resourceSnapshot, frozenRevision);
        m_is_frozen = true;
        return frozenGraph;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Discards candidates when not frozen. A frozen graph keeps its defended copies; the resource
     * snapshot and material leases belong to the execution owner.
     */
    @Override
    public void close() {
        requireOwnership();
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_open_editors.clear();
        if (!m_is_frozen) {
            m_prepared_passes.clear();
        }
    }

    void assertOwnerAndOpen(long passIdentifier) throws GraphValidationException {
        requireOwnership();
        if (m_is_closed || m_is_frozen) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, "assertOwnerAndOpen",
                    "transaction is closed or frozen");
        }
        if (!m_open_editors.contains(passIdentifier)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier, "assertOwnerAndOpen",
                    "this pass has no open editor");
        }
    }

    ResourceNode readResourceNode(long resourceNodeIdentifier) throws GraphValidationException {
        ResourceNode resourceNode = m_resource_nodes.get(resourceNodeIdentifier);
        if (resourceNode == null) {
            throw failure(RenderingErrorCode.STALE_HANDLE, 0L, "readResourceNode",
                    "resource collection is unknown");
        }
        return resourceNode;
    }

    void replaceResourceMembers(long passIdentifier, long resourceNodeIdentifier,
                                List<ResourceMember> members) throws GraphValidationException {
        assertOwnerAndOpen(passIdentifier);
        ResourceNode resourceNode = m_resource_nodes.get(resourceNodeIdentifier);
        if (resourceNode == null) {
            throw failure(RenderingErrorCode.STALE_HANDLE, passIdentifier,
                    "replaceResourceMembers", "resource collection is unknown");
        }
        if (resourceNode.getProviderPassIdentifier() != passIdentifier) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                    "replaceResourceMembers", "pass is not the provider of this collection");
        }
        ResourceNode replacedNode = resourceNode.withMembers(members,
                m_identity_allocator.allocateIdentifier());
        m_resource_nodes.put(resourceNodeIdentifier, replacedNode);
    }

    void acceptPreparedPass(PreparedPass preparedPass) throws GraphValidationException {
        long passIdentifier = preparedPass.getPassIdentifier();
        assertOwnerAndOpen(passIdentifier);
        if (preparedPass.getTransactionIdentifier() != m_transaction_identifier) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, passIdentifier,
                    "acceptPreparedPass", "prepared pass belongs to another transaction");
        }
        m_open_editors.remove(passIdentifier);
        m_prepared_passes.put(passIdentifier, preparedPass);
    }

    long allocateRenderingScopeIdentifier(long passIdentifier) throws GraphValidationException {
        assertOwnerAndOpen(passIdentifier);
        return m_identity_allocator.allocateIdentifier();
    }

    long getTransactionIdentifier() {
        return m_transaction_identifier;
    }

    /**
     * @return ExecutionIdentity Execution this preparation belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    RenderingLimits getLimits() {
        return m_limits;
    }

    boolean hasOpenEditors() {
        return !m_open_editors.isEmpty();
    }

    private Set<Long> passIdentifiers() {
        Set<Long> identifiers = new HashSet<>();
        for (RenderPassNode passNode : m_definition.getPassNodes()) {
            identifiers.add(passNode.getPassIdentifier());
        }
        return identifiers;
    }

    private RenderPassNode definitionPass(long passIdentifier) {
        for (RenderPassNode passNode : m_definition.getPassNodes()) {
            if (passNode.getPassIdentifier() == passIdentifier) {
                return passNode;
            }
        }
        throw new IllegalStateException("Definition lost pass " + passIdentifier);
    }

    private void requireOwnership() {
        if (Thread.currentThread() != m_owner_thread) {
            throw new IllegalStateException(
                    "Graph preparation must run on the coordination thread");
        }
    }

    private GraphValidationException failure(RenderingErrorCode errorCode, long passIdentifier,
                                             String operationName, String detail) {
        return new GraphValidationException(new RenderingFailure(errorCode, m_execution_identity,
                passIdentifier, null, operationName, detail, null));
    }
}
