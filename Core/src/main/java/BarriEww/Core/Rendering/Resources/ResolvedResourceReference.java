package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; valid only inside its FrameResourceView lease.
 * Stable native backing identity returned by realization. It never exposes a raw device handle
 * address and never outlives the view that produced it.
 */
public final class ResolvedResourceReference {
    private final ResourceHandle m_resource_handle;
    private final long m_backing_generation;
    private final long m_native_identifier;

    /**
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param long backingGeneration Backing generation; positive
     * @param long nativeIdentifier Opaque native identifier; positive
     * @throws IllegalArgumentException When an identity is not positive
     */
    public ResolvedResourceReference(ResourceHandle resourceHandle, long backingGeneration,
                                     long nativeIdentifier) {
        if (backingGeneration <= 0L || nativeIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Backing generation and native identifier must be positive");
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_backing_generation = backingGeneration;
        m_native_identifier = nativeIdentifier;
    }

    /**
     * @return ResourceHandle Canonical leaf
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return long Backing generation
     */
    public long getBackingGeneration() {
        return m_backing_generation;
    }

    /**
     * @return long Opaque native identifier
     */
    public long getNativeIdentifier() {
        return m_native_identifier;
    }
}
