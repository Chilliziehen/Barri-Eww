package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resource use actually submitted, as reported by SubmittedResourceUse96. The backing identity
 * is the realized physical backing, not the logical handle.
 */
public final class RenderingSubmittedResourceUse {
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_resource_range;
    private final AccessMode m_access_mode;
    private final long m_backing_identifier;
    private final long m_backing_generation;

    RenderingSubmittedResourceUse(ResourceHandle resourceHandle, ResourceRange resourceRange,
                                  AccessMode accessMode, long backingIdentifier,
                                  long backingGeneration) {
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_resource_range = Objects.requireNonNull(resourceRange, "resourceRange");
        m_access_mode = Objects.requireNonNull(accessMode, "accessMode");
        m_backing_identifier = backingIdentifier;
        m_backing_generation = backingGeneration;
    }

    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    public ResourceRange getResourceRange() {
        return m_resource_range;
    }

    public AccessMode getAccessMode() {
        return m_access_mode;
    }

    public long getBackingIdentifier() {
        return m_backing_identifier;
    }

    public long getBackingGeneration() {
        return m_backing_generation;
    }
}
