package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish to the frame coordinator and task building.
 * Complete deterministic plan of one execution: live passes, normalized uses, dependencies,
 * synchronization requirements, lifetimes, outputs and culled passes. It holds no mutable
 * definition, native owner or prerecorded matrix.
 */
public final class FramePlan {
    private final ExecutionIdentity m_execution_identity;
    private final List<PlannedPass> m_passes;
    private final List<PlannedResourceUse> m_resource_uses;
    private final List<PassDependency> m_dependencies;
    private final List<SynchronizationRequirement> m_synchronization_requirements;
    private final List<ResourceLifetime> m_resource_lifetimes;
    private final List<GraphOutputDeclaration> m_output_declarations;
    private final List<Long> m_culled_pass_identifiers;

    /**
     * @param ExecutionIdentity executionIdentity Execution this plan belongs to
     * @param List<PlannedPass> passes Live passes in execution order
     * @param List<PlannedResourceUse> resourceUses Normalized uses
     * @param List<PassDependency> dependencies Scheduling edges
     * @param List<SynchronizationRequirement> synchronizationRequirements Access requirements
     * @param List<ResourceLifetime> resourceLifetimes Lifetimes of canonical resources
     * @param List<GraphOutputDeclaration> outputDeclarations Effective outputs
     * @param List<Long> culledPassIdentifiers Passes removed by liveness analysis
     * @throws IllegalArgumentException When a list is null or a pass identity repeats
     */
    public FramePlan(ExecutionIdentity executionIdentity, List<PlannedPass> passes,
                     List<PlannedResourceUse> resourceUses, List<PassDependency> dependencies,
                     List<SynchronizationRequirement> synchronizationRequirements,
                     List<ResourceLifetime> resourceLifetimes,
                     List<GraphOutputDeclaration> outputDeclarations,
                     List<Long> culledPassIdentifiers) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_passes = List.copyOf(Objects.requireNonNull(passes, "passes"));
        m_resource_uses = List.copyOf(Objects.requireNonNull(resourceUses, "resourceUses"));
        m_dependencies = List.copyOf(Objects.requireNonNull(dependencies, "dependencies"));
        m_synchronization_requirements = List.copyOf(
                Objects.requireNonNull(synchronizationRequirements,
                        "synchronizationRequirements"));
        m_resource_lifetimes = List.copyOf(
                Objects.requireNonNull(resourceLifetimes, "resourceLifetimes"));
        m_output_declarations = List.copyOf(
                Objects.requireNonNull(outputDeclarations, "outputDeclarations"));
        m_culled_pass_identifiers = List.copyOf(
                Objects.requireNonNull(culledPassIdentifiers, "culledPassIdentifiers"));
        List<Long> observedPassIdentifiers = new ArrayList<>();
        for (PlannedPass plannedPass : m_passes) {
            if (observedPassIdentifiers.contains(plannedPass.getPassIdentifier())) {
                throw new IllegalArgumentException(
                        "Duplicate planned pass: " + plannedPass.getPassIdentifier());
            }
            observedPassIdentifiers.add(plannedPass.getPassIdentifier());
        }
    }

    /**
     * @return ExecutionIdentity Execution this plan belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return List<PlannedPass> Immutable live passes in execution order
     */
    public List<PlannedPass> getPasses() {
        return m_passes;
    }

    /**
     * @return List<PlannedResourceUse> Immutable normalized uses
     */
    public List<PlannedResourceUse> getResourceUses() {
        return m_resource_uses;
    }

    /**
     * @return List<PassDependency> Immutable scheduling edges
     */
    public List<PassDependency> getDependencies() {
        return m_dependencies;
    }

    /**
     * @return List<SynchronizationRequirement> Immutable access requirements
     */
    public List<SynchronizationRequirement> getSynchronizationRequirements() {
        return m_synchronization_requirements;
    }

    /**
     * @return List<ResourceLifetime> Immutable lifetimes
     */
    public List<ResourceLifetime> getResourceLifetimes() {
        return m_resource_lifetimes;
    }

    /**
     * @return List<GraphOutputDeclaration> Immutable effective outputs
     */
    public List<GraphOutputDeclaration> getOutputDeclarations() {
        return m_output_declarations;
    }

    /**
     * @return List<Long> Immutable culled pass identities
     */
    public List<Long> getCulledPassIdentifiers() {
        return m_culled_pass_identifiers;
    }

    /**
     * @param long passIdentifier Live pass identity
     * @return PlannedPass Planned pass with that identity
     * @throws IllegalArgumentException When no planned pass uses that identity
     */
    public PlannedPass getPass(long passIdentifier) {
        for (PlannedPass plannedPass : m_passes) {
            if (plannedPass.getPassIdentifier() == passIdentifier) {
                return plannedPass;
            }
        }
        throw new IllegalArgumentException("No planned pass " + passIdentifier);
    }

    /**
     * @param long passIdentifier Live pass identity
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param ResourceRange range Requested range
     * @param AccessMode accessMode Requested mode
     * @param Set<ResourceUsage> usages Requested usages
     * @return boolean Whether declared uses fully cover the request; holes are never authorized
     */
    public boolean allowsAccess(long passIdentifier, ResourceHandle resourceHandle,
                                ResourceRange range, AccessMode accessMode,
                                Set<ResourceUsage> usages) {
        List<ResourceRange> uncoveredRanges = new ArrayList<>();
        uncoveredRanges.add(range);
        for (PlannedResourceUse plannedUse : m_resource_uses) {
            if (plannedUse.getPassIdentifier() != passIdentifier
                    || !plannedUse.getResourceHandle().equals(resourceHandle)) {
                continue;
            }
            if (!coversMode(plannedUse, accessMode) || !coversUsages(plannedUse, accessMode,
                    usages)) {
                continue;
            }
            uncoveredRanges = subtractRanges(uncoveredRanges, plannedUse.getRange());
            if (uncoveredRanges.isEmpty()) {
                return true;
            }
        }
        return uncoveredRanges.isEmpty();
    }

    private boolean coversMode(PlannedResourceUse plannedUse, AccessMode accessMode) {
        if (accessMode.includesRead() && !plannedUse.getAccessMode().includesRead()) {
            return false;
        }
        return !accessMode.includesWrite() || plannedUse.getAccessMode().includesWrite();
    }

    private boolean coversUsages(PlannedResourceUse plannedUse, AccessMode accessMode,
                                 Set<ResourceUsage> usages) {
        for (ResourceUsage usage : usages) {
            boolean isGranted = false;
            if (accessMode.includesRead() && plannedUse.getReadUsages().contains(usage)) {
                isGranted = true;
            }
            if (accessMode.includesWrite() && plannedUse.getWriteUsages().contains(usage)) {
                isGranted = true;
            }
            if (!isGranted) {
                return false;
            }
        }
        return true;
    }

    private List<ResourceRange> subtractRanges(List<ResourceRange> uncoveredRanges,
                                               ResourceRange declaredRange) {
        List<ResourceRange> remainingRanges = new ArrayList<>();
        for (ResourceRange uncoveredRange : uncoveredRanges) {
            if (!uncoveredRange.overlaps(declaredRange)) {
                remainingRanges.add(uncoveredRange);
                continue;
            }
            remainingRanges.addAll(uncoveredRange.subtract(declaredRange));
        }
        return remainingRanges;
    }
}
