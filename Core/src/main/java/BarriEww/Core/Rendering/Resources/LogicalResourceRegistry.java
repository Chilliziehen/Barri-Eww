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
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread only. Publication state is replaced from the thread that
 * constructed the registry; snapshots are immutable values that outlive it.
 * Only logical identity allocator and publisher of the render graph. It never allocates GPU
 * memory and never reports completion facts.
 */
public final class LogicalResourceRegistry {
    private final long m_registry_identifier;
    private final int m_maximum_resource_count;
    private final Thread m_owner_thread;
    private final long[] m_slot_generations;
    private final ArrayDeque<Integer> m_available_slots = new ArrayDeque<>();
    private Map<ResourceHandle, LogicalResourceRecord> m_published_records = Map.of();
    private long m_revision = 1L;
    private ResourceEditTransaction m_open_transaction;
    private boolean m_is_closed;

    /**
     * @param long registryIdentifier Unique registry identity; positive
     * @param int maximumResourceCount Hard slot limit; positive
     * @throws IllegalArgumentException When a scalar is outside its domain
     */
    public LogicalResourceRegistry(long registryIdentifier, int maximumResourceCount) {
        if (registryIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "registryIdentifier must be positive: " + registryIdentifier);
        }
        if (maximumResourceCount <= 0) {
            throw new IllegalArgumentException(
                    "maximumResourceCount must be positive: " + maximumResourceCount);
        }
        m_registry_identifier = registryIdentifier;
        m_maximum_resource_count = maximumResourceCount;
        m_owner_thread = Thread.currentThread();
        m_slot_generations = new long[maximumResourceCount];
        for (int slotIndex = 0; slotIndex < maximumResourceCount; slotIndex++) {
            m_available_slots.addLast(slotIndex);
        }
    }

    /**
     * @return long Registry identity supplied at construction
     */
    public long getRegistryIdentifier() {
        return m_registry_identifier;
    }

    /**
     * @return long Publication revision; never a GPU completion signal
     */
    public long getRevision() {
        return m_revision;
    }

    /**
     * @return int Hard slot limit
     */
    public int getMaximumResourceCount() {
        return m_maximum_resource_count;
    }

    /**
     * @param long providerIdentifier Provider that will edit resources; positive
     * @return ResourceEditTransaction Open transaction that must be committed or closed
     * @throws IllegalStateException When called off the coordination thread, after close, or while
     *         another transaction is open
     */
    public ResourceEditTransaction beginEdit(long providerIdentifier) {
        requireCoordinationThread();
        if (m_is_closed) {
            throw new IllegalStateException("Registry is closed");
        }
        if (m_open_transaction != null) {
            throw new IllegalStateException("Another edit transaction is already open");
        }
        ResourceEditTransaction transaction = new ResourceEditTransaction(this, providerIdentifier,
                m_published_records);
        m_open_transaction = transaction;
        return transaction;
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution this snapshot belongs to
     * @return LogicalResourceSnapshot Immutable record set captured at the current revision
     * @throws IllegalStateException When called off the coordination thread, after close, or while
     *         a transaction is still open
     */
    public LogicalResourceSnapshot freeze(ExecutionIdentity executionIdentity) {
        requireCoordinationThread();
        if (m_is_closed) {
            throw new IllegalStateException("Registry is closed");
        }
        if (m_open_transaction != null) {
            throw new IllegalStateException("Cannot freeze while an edit transaction is open");
        }
        return new LogicalResourceSnapshot(executionIdentity, m_revision, m_published_records);
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @return ResourceDescription Published description of that handle
     * @throws RenderingOperationException When the handle is unknown to this registry
     */
    public ResourceDescription getDescription(ResourceHandle resourceHandle)
            throws RenderingOperationException {
        LogicalResourceRecord record = m_published_records.get(resourceHandle);
        if (record == null) {
            throw staleHandleFailure("getDescription", resourceHandle);
        }
        return record.getDescription();
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to resolve
     * @param ResourceRange resourceRange Range that must fit the published description
     * @return CanonicalResourceReference Canonical leaf and range
     * @throws RenderingOperationException When the handle is unknown or addresses a composite kind
     */
    public CanonicalResourceReference canonicalize(ResourceHandle resourceHandle,
                                                   ResourceRange resourceRange)
            throws RenderingOperationException {
        LogicalResourceRecord record = m_published_records.get(resourceHandle);
        if (record == null) {
            throw staleHandleFailure("canonicalize", resourceHandle);
        }
        ResourceKind resourceKind = record.getResourceHandle().getResourceKind();
        if (resourceKind == ResourceKind.MATERIAL || resourceKind == ResourceKind.MESH) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.TYPE_MISMATCH, null, 0L, resourceHandle, "canonicalize",
                    "composite resources must be expanded before access", null));
        }
        record.getDescription().validateRange(resourceRange);
        return new CanonicalResourceReference(resourceHandle, resourceRange);
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Discards any open transaction, refuses future publication and drops the current maps.
     */
    public void close() {
        requireCoordinationThread();
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        if (m_open_transaction != null) {
            ResourceEditTransaction openTransaction = m_open_transaction;
            m_open_transaction = null;
            openTransaction.abandon();
        }
        m_published_records = Map.of();
        m_available_slots.clear();
    }

    /**
     * @return boolean Whether future publication and snapshots are refused
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    int allocateSlotIndex() {
        Integer slotIndex = m_available_slots.pollFirst();
        if (slotIndex == null) {
            throw new IllegalStateException("Resource budget is exhausted: "
                    + m_maximum_resource_count + " slots");
        }
        return slotIndex;
    }

    long nextSlotGeneration(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= m_maximum_resource_count) {
            throw new IllegalArgumentException("Slot index out of range: " + slotIndex);
        }
        long currentGeneration = m_slot_generations[slotIndex];
        if (currentGeneration == Long.MAX_VALUE - 1L) {
            m_slot_generations[slotIndex] = Long.MAX_VALUE;
            return -1L;
        }
        m_slot_generations[slotIndex] = currentGeneration + 1L;
        return m_slot_generations[slotIndex];
    }

    void returnUnpublishedSlot(int slotIndex) {
        m_available_slots.addLast(slotIndex);
    }

    void publish(Map<ResourceHandle, LogicalResourceRecord> publishedRecords,
                 List<Integer> retiredSlotIndices) {
        requireCoordinationThread();
        if (m_is_closed) {
            throw new IllegalStateException("Registry is closed");
        }
        m_published_records = Map.copyOf(publishedRecords);
        m_revision = m_revision + 1L;
        m_open_transaction = null;
        for (Integer retiredSlotIndex : retiredSlotIndices) {
            m_available_slots.addLast(retiredSlotIndex);
        }
    }

    Map<ResourceHandle, LogicalResourceRecord> publishedRecordsSnapshot() {
        return m_published_records;
    }

    void clearOpenTransaction(ResourceEditTransaction transaction) {
        if (m_open_transaction == transaction) {
            m_open_transaction = null;
        }
    }

    private void requireCoordinationThread() {
        if (Thread.currentThread() != m_owner_thread) {
            throw new IllegalStateException("Registry operations must run on the coordination thread");
        }
    }

    private RenderingOperationException staleHandleFailure(String operationName,
                                                           ResourceHandle resourceHandle) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.STALE_HANDLE, null, 0L, resourceHandle, operationName,
                "handle is not published in this registry", null));
    }
}
