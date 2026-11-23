package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One realized physical resource as reported by ResolvedResource112. It carries logical backing
 * identity only and never a backend handle.
 */
public final class RenderingResolvedResource {
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_resource_range;
    private final long m_backing_identifier;
    private final long m_backing_generation;
    private final long m_capability_mask;
    private final long m_table_entry_identifier;

    RenderingResolvedResource(ResourceHandle resourceHandle, ResourceRange resourceRange,
                              long backingIdentifier, long backingGeneration,
                              long capabilityMask, long tableEntryIdentifier) {
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_resource_range = Objects.requireNonNull(resourceRange, "resourceRange");
        m_backing_identifier = backingIdentifier;
        m_backing_generation = backingGeneration;
        m_capability_mask = capabilityMask;
        m_table_entry_identifier = tableEntryIdentifier;
    }

    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    public ResourceRange getResourceRange() {
        return m_resource_range;
    }

    public long getBackingIdentifier() {
        return m_backing_identifier;
    }

    public long getBackingGeneration() {
        return m_backing_generation;
    }

    public long getCapabilityMask() {
        return m_capability_mask;
    }

    public long getTableEntryIdentifier() {
        return m_table_entry_identifier;
    }
}
