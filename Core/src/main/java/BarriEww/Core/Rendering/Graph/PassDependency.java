package BarriEww.Core.Rendering.Graph;

import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a frame plan.
 * Scheduling edge between two live passes. Explicit order edges may carry no hazard.
 */
public final class PassDependency {
    private final long m_source_pass_identifier;
    private final long m_destination_pass_identifier;
    private final Set<HazardKind> m_hazard_kinds;
    private final boolean m_is_explicit_order;

    /**
     * @param long sourcePassIdentifier Source live pass; positive
     * @param long destinationPassIdentifier Destination live pass; positive and different
     * @param Set<HazardKind> hazardKinds Hazards this edge resolves
     * @param boolean isExplicitOrder Whether the edge comes from an explicit order constraint
     * @throws IllegalArgumentException When an identity is invalid or both are equal
     */
    public PassDependency(long sourcePassIdentifier, long destinationPassIdentifier,
                          Set<HazardKind> hazardKinds, boolean isExplicitOrder) {
        if (sourcePassIdentifier <= 0L || destinationPassIdentifier <= 0L) {
            throw new IllegalArgumentException("Dependency endpoints must be positive");
        }
        if (sourcePassIdentifier == destinationPassIdentifier) {
            throw new IllegalArgumentException("A dependency needs two distinct passes");
        }
        m_source_pass_identifier = sourcePassIdentifier;
        m_destination_pass_identifier = destinationPassIdentifier;
        m_hazard_kinds = Set.copyOf(Objects.requireNonNull(hazardKinds, "hazardKinds"));
        m_is_explicit_order = isExplicitOrder;
    }

    /**
     * @return long Source live pass
     */
    public long getSourcePassIdentifier() {
        return m_source_pass_identifier;
    }

    /**
     * @return long Destination live pass
     */
    public long getDestinationPassIdentifier() {
        return m_destination_pass_identifier;
    }

    /**
     * @return Set<HazardKind> Hazards this edge resolves
     */
    public Set<HazardKind> getHazardKinds() {
        return m_hazard_kinds;
    }

    /**
     * @return boolean Whether the edge comes from an explicit order constraint
     */
    public boolean isExplicitOrder() {
        return m_is_explicit_order;
    }
}
