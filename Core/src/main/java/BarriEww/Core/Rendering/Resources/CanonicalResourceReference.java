package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Canonical leaf handle plus the exact range that was requested. Only snapshot canonicalization
 * constructs validated references; the constructor rejects composite kinds.
 */
public final class CanonicalResourceReference {
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_range;

    CanonicalResourceReference(ResourceHandle resourceHandle, ResourceRange range) {
        ResourceKind resourceKind = Objects.requireNonNull(resourceHandle, "resourceHandle")
                .getResourceKind();
        if (resourceKind != ResourceKind.IMAGE && resourceKind != ResourceKind.BUFFER) {
            throw new IllegalArgumentException(
                    "Canonical references address IMAGE or BUFFER leaves only: " + resourceKind);
        }
        m_resource_handle = resourceHandle;
        m_range = Objects.requireNonNull(range, "range");
    }

    /**
     * @return ResourceHandle Canonical leaf identity
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Exact requested range
     */
    public ResourceRange getRange() {
        return m_range;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CanonicalResourceReference otherReference)) {
            return false;
        }
        return m_resource_handle.equals(otherReference.m_resource_handle)
                && m_range.equals(otherReference.m_range);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_resource_handle, m_range);
    }

    @Override
    public String toString() {
        return "CanonicalResourceReference[" + m_resource_handle + ", " + m_range + "]";
    }
}
