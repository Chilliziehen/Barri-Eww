package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Coordination-thread only; one transaction is open per registry at a time.
 * Publishes resource editions atomically. Issued identities are never rolled back: an aborted
 * transaction returns its slots while the consumed generations stay consumed.
 */
public final class ResourceEditTransaction implements AutoCloseable {
    private static final int m_cycle_visit_white = 0;
    private static final int m_cycle_visit_gray = 1;
    private static final int m_cycle_visit_black = 2;

    private final LogicalResourceRegistry m_registry;
    private final long m_provider_identifier;
    private final Map<ResourceHandle, LogicalResourceRecord> m_candidate_records;
    private final List<ResourceHandle> m_issued_handles = new ArrayList<>();
    private final List<ResourceHandle> m_removed_handles = new ArrayList<>();
    private boolean m_is_finished;

    ResourceEditTransaction(LogicalResourceRegistry registry, long providerIdentifier,
                            Map<ResourceHandle, LogicalResourceRecord> publishedRecords) {
        if (providerIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "providerIdentifier must be positive: " + providerIdentifier);
        }
        m_registry = Objects.requireNonNull(registry, "registry");
        m_provider_identifier = providerIdentifier;
        m_candidate_records = new HashMap<>(publishedRecords);
    }

    /**
     * @return long Provider that owns this transaction
     */
    public long getProviderIdentifier() {
        return m_provider_identifier;
    }

    /**
     * @param ResourceDescription description Complete specification of the new resource
     * @param List<ResourceHandle> dependencies Composite dependencies; must already exist
     * @param List<ResourceRange> initialContentRanges Ranges this resource initializes
     * @return ResourceHandle Freshly issued handle; never reissued after this transaction
     * @throws IllegalStateException When the transaction is finished or the budget is exhausted
     * @throws IllegalArgumentException When a dependency is unknown or a range does not fit
     */
    public ResourceHandle create(ResourceDescription description,
                                 List<ResourceHandle> dependencies,
                                 List<ResourceRange> initialContentRanges) {
        requireOpen();
        Objects.requireNonNull(description, "description");
        List<ResourceHandle> checkedDependencies = List.copyOf(
                Objects.requireNonNull(dependencies, "dependencies"));
        for (ResourceHandle dependencyHandle : checkedDependencies) {
            if (!m_candidate_records.containsKey(dependencyHandle)) {
                throw new IllegalArgumentException(
                        "Dependency is not published or issued in this transaction: "
                                + dependencyHandle);
            }
        }
        int slotIndex = m_registry.allocateSlotIndex();
        long slotGeneration = m_registry.nextSlotGeneration(slotIndex);
        while (slotGeneration < 0L) {
            slotIndex = m_registry.allocateSlotIndex();
            slotGeneration = m_registry.nextSlotGeneration(slotIndex);
        }
        ResourceHandle resourceHandle = new ResourceHandle(m_registry.getRegistryIdentifier(),
                slotIndex, slotGeneration, description.getResourceKind());
        LogicalResourceRecord record = new LogicalResourceRecord(resourceHandle, description, 1L,
                1L, checkedDependencies, initialContentRanges, m_provider_identifier);
        m_candidate_records.put(resourceHandle, record);
        m_issued_handles.add(resourceHandle);
        return resourceHandle;
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to edit
     * @param ResourceDescription description Replacement specification
     * @param List<ResourceHandle> dependencies Replacement dependencies
     * @param List<ResourceRange> initialContentRanges Replacement initialized ranges
     * @throws IllegalStateException When the handle is not part of this transaction
     */
    public void replaceDescription(ResourceHandle resourceHandle, ResourceDescription description,
                                   List<ResourceHandle> dependencies,
                                   List<ResourceRange> initialContentRanges) {
        requireOpen();
        LogicalResourceRecord record = requireCandidateRecord(resourceHandle);
        m_candidate_records.put(resourceHandle, record.replaceDescription(description,
                dependencies, initialContentRanges, m_provider_identifier));
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to edit
     * @param long contentVersion New content version; strictly greater than the current one
     * @param List<ResourceRange> initialContentRanges Replacement initialized ranges
     * @throws IllegalStateException When the handle is not part of this transaction
     */
    public void replaceContent(ResourceHandle resourceHandle, long contentVersion,
                               List<ResourceRange> initialContentRanges) {
        requireOpen();
        LogicalResourceRecord record = requireCandidateRecord(resourceHandle);
        m_candidate_records.put(resourceHandle,
                record.replaceContent(contentVersion, initialContentRanges));
    }

    /**
     * @param ResourceHandle resourceHandle Exact handle to remove
     * @throws IllegalStateException When the handle is not part of this transaction, or another
     *         record still depends on it at commit time
     */
    public void remove(ResourceHandle resourceHandle) {
        requireOpen();
        requireCandidateRecord(resourceHandle);
        m_candidate_records.remove(resourceHandle);
        m_removed_handles.add(resourceHandle);
    }

    /**
     * @throws IllegalStateException When the transaction is already finished
     * @throws IllegalArgumentException When a dependency is missing after removal or a composite
     *         dependency cycle exists
     */
    public void commit() {
        requireOpen();
        for (LogicalResourceRecord record : m_candidate_records.values()) {
            for (ResourceHandle dependencyHandle : record.getDependencyHandles()) {
                if (!m_candidate_records.containsKey(dependencyHandle)) {
                    throw new IllegalArgumentException("Record " + record.getResourceHandle()
                            + " depends on a removed or missing handle " + dependencyHandle);
                }
            }
        }
        requireAcyclicCompositeDependencies();
        List<Integer> retiredSlotIndices = new ArrayList<>();
        Set<ResourceHandle> publishedHandles = m_registry.publishedRecordsSnapshot().keySet();
        for (ResourceHandle removedHandle : m_removed_handles) {
            if (publishedHandles.contains(removedHandle)) {
                retiredSlotIndices.add(removedHandle.getSlotIndex());
            }
        }
        for (ResourceHandle issuedHandle : m_issued_handles) {
            if (!m_candidate_records.containsKey(issuedHandle)) {
                retiredSlotIndices.add(issuedHandle.getSlotIndex());
            }
        }
        m_registry.publish(m_candidate_records, retiredSlotIndices);
        m_is_finished = true;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Discards unpublished candidates and returns their slots while keeping consumed generations.
     */
    @Override
    public void close() {
        abandon();
    }

    void abandon() {
        if (m_is_finished) {
            return;
        }
        m_is_finished = true;
        for (ResourceHandle issuedHandle : m_issued_handles) {
            if (!m_registry.publishedRecordsSnapshot().containsKey(issuedHandle)) {
                m_registry.returnUnpublishedSlot(issuedHandle.getSlotIndex());
            }
        }
        m_candidate_records.clear();
        m_removed_handles.clear();
        m_registry.clearOpenTransaction(this);
    }

    private LogicalResourceRecord requireCandidateRecord(ResourceHandle resourceHandle) {
        LogicalResourceRecord record = m_candidate_records.get(resourceHandle);
        if (record == null) {
            throw new IllegalStateException(
                    "Handle does not belong to this transaction: " + resourceHandle);
        }
        return record;
    }

    private void requireOpen() {
        if (m_is_finished) {
            throw new IllegalStateException("Edit transaction is already finished");
        }
    }

    private void requireAcyclicCompositeDependencies() {
        Map<ResourceHandle, Integer> visitStates = new HashMap<>();
        for (ResourceHandle resourceHandle : m_candidate_records.keySet()) {
            requireAcyclicFor(resourceHandle, visitStates);
        }
    }

    private void requireAcyclicFor(ResourceHandle resourceHandle,
                                   Map<ResourceHandle, Integer> visitStates) {
        Integer visitState = visitStates.get(resourceHandle);
        if (visitState != null && visitState == m_cycle_visit_black) {
            return;
        }
        if (visitState != null && visitState == m_cycle_visit_gray) {
            throw new IllegalArgumentException(
                    "Composite dependency cycle detected at " + resourceHandle);
        }
        visitStates.put(resourceHandle, m_cycle_visit_gray);
        LogicalResourceRecord record = m_candidate_records.get(resourceHandle);
        if (record != null) {
            for (ResourceHandle dependencyHandle : record.getDependencyHandles()) {
                requireAcyclicFor(dependencyHandle, visitStates);
            }
        }
        visitStates.put(resourceHandle, m_cycle_visit_black);
    }
}
