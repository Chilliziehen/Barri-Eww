package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a receipt.
 * Actual submitted use of one logical range on one physical backing. A logical range split across
 * several backings yields several records.
 */
public final class SubmissionResourceUse {
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_resource_range;
    private final AccessMode m_access_mode;
    private final long m_backing_identifier;
    private final long m_backing_generation;

    /**
     * @param ResourceHandle resourceHandle Logical leaf
     * @param ResourceRange resourceRange Logical range actually used
     * @param AccessMode accessMode Mode used by the submission
     * @param long backingIdentifier Physical backing identity; positive
     * @param long backingGeneration Physical backing generation; positive
     * @throws IllegalArgumentException When a backing identity is not positive
     */
    public SubmissionResourceUse(ResourceHandle resourceHandle, ResourceRange resourceRange,
                                 AccessMode accessMode, long backingIdentifier,
                                 long backingGeneration) {
        if (backingIdentifier <= 0L || backingGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "Backing identifier and generation must be positive");
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_resource_range = Objects.requireNonNull(resourceRange, "resourceRange");
        m_access_mode = Objects.requireNonNull(accessMode, "accessMode");
        m_backing_identifier = backingIdentifier;
        m_backing_generation = backingGeneration;
    }

    /**
     * @return ResourceHandle Logical leaf
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Logical range actually used
     */
    public ResourceRange getResourceRange() {
        return m_resource_range;
    }

    /**
     * @return AccessMode Mode used by the submission
     */
    public AccessMode getAccessMode() {
        return m_access_mode;
    }

    /**
     * @return long Physical backing identity
     */
    public long getBackingIdentifier() {
        return m_backing_identifier;
    }

    /**
     * @return long Physical backing generation
     */
    public long getBackingGeneration() {
        return m_backing_generation;
    }
}
