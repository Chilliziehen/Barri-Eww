package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable record set published to one execution; closed by the frame owner.
 * Readers must not race a close. The snapshot holds strong references, so slot reuse never changes
 * what an old execution observes.
 */
public final class LogicalResourceSnapshot implements AutoCloseable {
    private static final ResourceHandleComparator m_handle_comparator =
            new ResourceHandleComparator();

    private final ExecutionIdentity m_execution_identity;
    private final long m_registry_revision;
    private final Map<ResourceHandle, LogicalResourceRecord> m_records;
    private boolean m_is_closed;

    LogicalResourceSnapshot(ExecutionIdentity executionIdentity, long registryRevision,
                            Map<ResourceHandle, LogicalResourceRecord> records) {
        if (registryRevision <= 0L) {
            throw new IllegalArgumentException(
                    "registryRevision must be positive: " + registryRevision);
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_registry_revision = registryRevision;
        m_records = Map.copyOf(records);
    }

    /**
     * @return ExecutionIdentity Execution this snapshot was frozen for
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Registry revision captured at freeze time
     */
    public long getRegistryRevision() {
        return m_registry_revision;
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return ResourceDescription Published description
     * @throws RenderingOperationException When the snapshot is closed or the handle is unknown
     */
    public ResourceDescription getDescription(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        return requireRecord(resourceHandle, "getDescription").getDescription();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return long Description revision of that record
     * @throws RenderingOperationException When the snapshot is closed or the handle is unknown
     */
    public long getDescriptionRevision(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        return requireRecord(resourceHandle, "getDescriptionRevision").getDescriptionRevision();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return long Content version of that record
     * @throws RenderingOperationException When the snapshot is closed or the handle is unknown
     */
    public long getContentVersion(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        return requireRecord(resourceHandle, "getContentVersion").getContentVersion();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return List<ResourceHandle> Immutable dependency handles
     * @throws RenderingOperationException When the snapshot is closed or the handle is unknown
     */
    public List<ResourceHandle> getDependencies(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        return requireRecord(resourceHandle, "getDependencies").getDependencyHandles();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return List<ResourceRange> Immutable initialized ranges
     * @throws RenderingOperationException When the snapshot is closed or the handle is unknown
     */
    public List<ResourceRange> getInitialContentRanges(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        return requireRecord(resourceHandle, "getInitialContentRanges").getInitialContentRanges();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to canonicalize
     * @param ResourceRange resourceRange Requested range
     * @return CanonicalResourceReference Canonical leaf and validated range
     * @throws RenderingOperationException When the handle is unknown or addresses a composite
     * @throws IllegalArgumentException When the range does not fit the description
     */
    public CanonicalResourceReference canonicalize(ResourceHandle resourceHandle,
                                                   ResourceRange resourceRange)
            throws RenderingOperationException {
        LogicalResourceRecord record = requireRecord(resourceHandle, "canonicalize");
        ResourceKind resourceKind = record.getResourceHandle().getResourceKind();
        if (resourceKind == ResourceKind.MATERIAL || resourceKind == ResourceKind.MESH) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.TYPE_MISMATCH, m_execution_identity, 0L, resourceHandle,
                    "canonicalize", "composite resources must be expanded before access", null));
        }
        record.getDescription().validateRange(resourceRange);
        return new CanonicalResourceReference(resourceHandle, resourceRange);
    }

    /**
     * @param CanonicalResourceReference canonicalReference Reference that must already be canonical
     * @return CanonicalResourceReference The same reference after re-validating its leaf and range
     * @throws RenderingOperationException When the snapshot is closed or the leaf is unknown
     * @throws IllegalArgumentException When the range no longer fits the leaf
     */
    public CanonicalResourceReference canonicalize(CanonicalResourceReference canonicalReference)
            throws RenderingOperationException {
        Objects.requireNonNull(canonicalReference, "canonicalReference");
        return canonicalize(canonicalReference.getResourceHandle(), canonicalReference.getRange());
    }

    /**
     * @param ResourceHandle resourceHandle Composite or leaf handle to expand
     * @param int maximumDependencyDepth Maximum expansion depth; positive
     * @param int maximumLeafCount Maximum number of leaves; positive
     * @return List<ResourceHandle> Sorted canonical leaf handles
     * @throws RenderingOperationException When a dependency is missing, a cycle exists, or a
     *         budget is exceeded
     */
    public List<ResourceHandle> enumerateLeaves(ResourceHandle resourceHandle,
                                                int maximumDependencyDepth,
                                                int maximumLeafCount)
            throws RenderingOperationException {
        if (maximumDependencyDepth <= 0 || maximumLeafCount <= 0) {
            throw new IllegalArgumentException("Expansion budgets must be positive");
        }
        List<ResourceHandle> leafHandles = new ArrayList<>();
        expandLeaves(resourceHandle, 0, maximumDependencyDepth, maximumLeafCount,
                new LinkedHashSet<>(), leafHandles);
        leafHandles.sort(m_handle_comparator);
        return List.copyOf(leafHandles);
    }

    private void expandLeaves(ResourceHandle resourceHandle, int currentDepth,
                               int maximumDependencyDepth, int maximumLeafCount,
                               Set<ResourceHandle> visitedHandles,
                               List<ResourceHandle> leafHandles)
            throws RenderingOperationException {
        requireOpen("enumerateLeaves");
        if (currentDepth > maximumDependencyDepth) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.BUDGET_EXCEEDED, m_execution_identity, 0L, resourceHandle,
                    "enumerateLeaves", "dependency depth budget exceeded", null));
        }
        if (!visitedHandles.add(resourceHandle)) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.DEPENDENCY_CYCLE, m_execution_identity, 0L, resourceHandle,
                    "enumerateLeaves", "dependency cycle detected", null));
        }
        LogicalResourceRecord record = m_records.get(resourceHandle);
        if (record == null) {
            throw staleHandleFailure("enumerateLeaves", resourceHandle);
        }
        ResourceKind resourceKind = record.getResourceHandle().getResourceKind();
        if (resourceKind == ResourceKind.IMAGE || resourceKind == ResourceKind.BUFFER) {
            if (leafHandles.size() >= maximumLeafCount) {
                throw new RenderingOperationException(new RenderingFailure(
                        RenderingErrorCode.BUDGET_EXCEEDED, m_execution_identity, 0L,
                        resourceHandle, "enumerateLeaves", "leaf count budget exceeded", null));
            }
            leafHandles.add(resourceHandle);
            return;
        }
        for (ResourceHandle dependencyHandle : record.getDependencyHandles()) {
            expandLeaves(dependencyHandle, currentDepth + 1, maximumDependencyDepth,
                    maximumLeafCount, visitedHandles, leafHandles);
        }
    }

    /**
     * @param ResourceHandle resourceHandle Composite or leaf handle to expand
     * @return List<ResourceHandle> Sorted canonical leaf handles
     * @throws RenderingOperationException When a dependency is missing or a cycle exists
     */
    public List<ResourceHandle> enumerateLeaves(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        requireOpen("enumerateLeaves");
        Set<ResourceHandle> visitedHandles = new LinkedHashSet<>();
        List<ResourceHandle> leafHandles = new ArrayList<>();
        Deque<ResourceHandle> pendingHandles = new ArrayDeque<>();
        Deque<ResourceHandle> activePath = new ArrayDeque<>();
        pendingHandles.addLast(resourceHandle);
        while (!pendingHandles.isEmpty()) {
            ResourceHandle currentHandle = pendingHandles.removeLast();
            if (activePath.contains(currentHandle)) {
                throw new RenderingOperationException(new RenderingFailure(
                        RenderingErrorCode.DEPENDENCY_CYCLE, m_execution_identity, 0L,
                        currentHandle, "enumerateLeaves", "dependency cycle detected", null));
            }
            if (!visitedHandles.add(currentHandle)) {
                continue;
            }
            LogicalResourceRecord record = m_records.get(currentHandle);
            if (record == null) {
                throw staleHandleFailure("enumerateLeaves", currentHandle);
            }
            ResourceKind resourceKind = record.getResourceHandle().getResourceKind();
            if (resourceKind == ResourceKind.IMAGE || resourceKind == ResourceKind.BUFFER) {
                leafHandles.add(currentHandle);
                continue;
            }
            activePath.addLast(currentHandle);
            for (ResourceHandle dependencyHandle : record.getDependencyHandles()) {
                if (activePath.contains(dependencyHandle)) {
                    throw new RenderingOperationException(new RenderingFailure(
                            RenderingErrorCode.DEPENDENCY_CYCLE, m_execution_identity, 0L,
                            dependencyHandle, "enumerateLeaves",
                            "dependency cycle detected", null));
                }
                pendingHandles.addLast(dependencyHandle);
            }
            activePath.removeLast();
        }
        leafHandles.sort(m_handle_comparator);
        return List.copyOf(leafHandles);
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Marks this snapshot closed for further reads.
     */
    @Override
    public void close() {
        m_is_closed = true;
    }

    /**
     * @return boolean Whether this snapshot refuses further reads
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    private LogicalResourceRecord requireRecord(ResourceHandle resourceHandle,
                                                String operationName)
            throws RenderingOperationException {
        requireOpen(operationName);
        LogicalResourceRecord record = m_records.get(resourceHandle);
        if (record == null) {
            throw staleHandleFailure(operationName, resourceHandle);
        }
        return record;
    }

    private void requireOpen(String operationName) throws RenderingOperationException {
        if (m_is_closed) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.STALE_HANDLE, m_execution_identity, 0L, null,
                    operationName, "snapshot is already closed", null));
        }
    }

    private RenderingOperationException staleHandleFailure(String operationName,
                                                           ResourceHandle resourceHandle) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.STALE_HANDLE, m_execution_identity, 0L, resourceHandle,
                operationName, "handle is not part of this snapshot", null));
    }

    /**
     * @note ThreadSafety: Stateless comparator; safe to share.
     * Orders handles by registry, slot and generation so iteration never depends on hashing.
     */
    private static final class ResourceHandleComparator
            implements Comparator<ResourceHandle> {
        @Override
        public int compare(ResourceHandle leftHandle, ResourceHandle rightHandle) {
            int registryComparison = Long.compare(leftHandle.getRegistryIdentifier(),
                    rightHandle.getRegistryIdentifier());
            if (registryComparison != 0) {
                return registryComparison;
            }
            int slotComparison = Integer.compare(leftHandle.getSlotIndex(),
                    rightHandle.getSlotIndex());
            if (slotComparison != 0) {
                return slotComparison;
            }
            return Long.compare(leftHandle.getSlotGeneration(),
                    rightHandle.getSlotGeneration());
        }
    }
}
