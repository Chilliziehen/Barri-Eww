package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a frame plan.
 * Logical access and state requirement between two passes, or against the execution entry/exit.
 * It stores no backend layout, queue family, fence or completion token.
 */
public final class SynchronizationRequirement {
    private final long m_source_pass_identifier;
    private final long m_destination_pass_identifier;
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_range;
    private final Set<ResourceUsage> m_source_usages;
    private final Set<ResourceUsage> m_destination_usages;
    private final Set<HazardKind> m_hazard_kinds;

    /**
     * @param long sourcePassIdentifier Source pass, or zero for the execution entry
     * @param long destinationPassIdentifier Destination pass, or zero for the execution exit
     * @param ResourceHandle resourceHandle Canonical leaf involved
     * @param ResourceRange range Range involved
     * @param Set<ResourceUsage> sourceUsages Usages on the source side
     * @param Set<ResourceUsage> destinationUsages Usages on the destination side
     * @param Set<HazardKind> hazardKinds Hazards covered by this requirement
     * @throws IllegalArgumentException When both endpoints are zero or a pass identity is negative
     */
    public SynchronizationRequirement(long sourcePassIdentifier, long destinationPassIdentifier,
                                      ResourceHandle resourceHandle, ResourceRange range,
                                      Set<ResourceUsage> sourceUsages,
                                      Set<ResourceUsage> destinationUsages,
                                      Set<HazardKind> hazardKinds) {
        if (sourcePassIdentifier < 0L || destinationPassIdentifier < 0L) {
            throw new IllegalArgumentException("Pass identities must not be negative");
        }
        if (sourcePassIdentifier == 0L && destinationPassIdentifier == 0L) {
            throw new IllegalArgumentException("At least one endpoint must be a live pass");
        }
        if (sourcePassIdentifier != 0L && sourcePassIdentifier == destinationPassIdentifier) {
            throw new IllegalArgumentException(
                    "A requirement needs two distinct passes");
        }
        m_source_pass_identifier = sourcePassIdentifier;
        m_destination_pass_identifier = destinationPassIdentifier;
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_range = Objects.requireNonNull(range, "range");
        m_source_usages = Set.copyOf(Objects.requireNonNull(sourceUsages, "sourceUsages"));
        m_destination_usages = Set.copyOf(
                Objects.requireNonNull(destinationUsages, "destinationUsages"));
        m_hazard_kinds = Set.copyOf(Objects.requireNonNull(hazardKinds, "hazardKinds"));
    }

    /**
     * @return long Source pass, or zero for the execution entry
     */
    public long getSourcePassIdentifier() {
        return m_source_pass_identifier;
    }

    /**
     * @return long Destination pass, or zero for the execution exit
     */
    public long getDestinationPassIdentifier() {
        return m_destination_pass_identifier;
    }

    /**
     * @return ResourceHandle Canonical leaf involved
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Range involved
     */
    public ResourceRange getRange() {
        return m_range;
    }

    /**
     * @return Set<ResourceUsage> Usages on the source side
     */
    public Set<ResourceUsage> getSourceUsages() {
        return m_source_usages;
    }

    /**
     * @return Set<ResourceUsage> Usages on the destination side
     */
    public Set<ResourceUsage> getDestinationUsages() {
        return m_destination_usages;
    }

    /**
     * @return Set<HazardKind> Hazards covered
     */
    public Set<HazardKind> getHazardKinds() {
        return m_hazard_kinds;
    }
}
