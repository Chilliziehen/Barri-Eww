package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for frame plan values, access coverage and lifetime rules. */
class FramePlanTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(91L, 1L, 1L, 0L);
    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(91L, 0, 1L, ResourceKind.BUFFER);

    private static PreparedPass createPreparedPass(long passIdentifier) {
        return new PreparedPass(passIdentifier, 1L, true,
                new RenderingDescription(List.of(), List.of(), null, null),
                new BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot(
                        m_execution_identity, Map.of()), List.of(), 0L, List.of(), List.of());
    }

    private static PlannedResourceUse createUse(long passIdentifier, long byteOffset,
                                                long byteCount, AccessMode accessMode) {
        return new PlannedResourceUse(passIdentifier, m_buffer_handle,
                ResourceRange.createBufferRange(byteOffset, byteCount), accessMode,
                Set.of(ResourceUsage.STORAGE), Set.of(ResourceUsage.STORAGE),
                InitializationAction.NONE, WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE,
                List.of("test"));
    }

    private static FramePlan createPlan(List<PlannedResourceUse> resourceUses) {
        return new FramePlan(m_execution_identity,
                List.of(new PlannedPass(1L, 0, 0, PassExecutionDomain.COMPUTE,
                        createPreparedPass(1L), List.of())),
                resourceUses,
                List.of(new PassDependency(1L, 2L, Set.of(HazardKind.READ_AFTER_WRITE), false)),
                List.of(new SynchronizationRequirement(0L, 1L, m_buffer_handle,
                        ResourceRange.createBufferRange(0L, 16L), Set.of(), Set.of(
                        ResourceUsage.STORAGE), Set.of(HazardKind.EXTERNAL_ENTRY))),
                List.of(new ResourceLifetime(m_buffer_handle, 0, 0,
                        Set.of(ResourceUsage.STORAGE), false, false)),
                List.of(), List.of(9L));
    }

    @Test
    void planExposesItsSectionsAndPassLookup() {
        FramePlan plan = createPlan(List.of(createUse(1L, 0L, 16L, AccessMode.WRITE)));

        assertEquals(m_execution_identity, plan.getExecutionIdentity());
        assertEquals(1, plan.getPasses().size());
        assertEquals(1L, plan.getPass(1L).getPassIdentifier());
        assertEquals(1, plan.getResourceUses().size());
        assertEquals(1, plan.getDependencies().size());
        assertEquals(1, plan.getSynchronizationRequirements().size());
        assertEquals(1, plan.getResourceLifetimes().size());
        assertEquals(List.of(9L), plan.getCulledPassIdentifiers());
        assertThrows(IllegalArgumentException.class, () -> plan.getPass(2L));
        assertThrows(IllegalArgumentException.class, () -> new FramePlan(m_execution_identity,
                List.of(new PlannedPass(1L, 0, 0, PassExecutionDomain.COMPUTE,
                                createPreparedPass(1L), List.of()),
                        new PlannedPass(1L, 1, 1, PassExecutionDomain.COMPUTE,
                                createPreparedPass(1L), List.of())),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
    }

    @Test
    void accessCoverageRequiresEveryByteAndNeverFillsHoles() {
        FramePlan plan = createPlan(List.of(
                createUse(1L, 0L, 8L, AccessMode.WRITE),
                createUse(1L, 12L, 4L, AccessMode.WRITE)));

        assertFalse(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 16L), AccessMode.WRITE,
                Set.of(ResourceUsage.STORAGE)));
        assertTrue(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(2L, 4L), AccessMode.WRITE,
                Set.of(ResourceUsage.STORAGE)));
        assertFalse(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(8L, 4L), AccessMode.WRITE,
                Set.of(ResourceUsage.STORAGE)));
        assertTrue(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(12L, 4L), AccessMode.WRITE,
                Set.of(ResourceUsage.STORAGE)));
        assertFalse(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 16L), AccessMode.READ_WRITE,
                Set.of(ResourceUsage.STORAGE)));
        assertFalse(plan.allowsAccess(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 16L), AccessMode.WRITE,
                Set.of(ResourceUsage.SAMPLED)));
        assertFalse(plan.allowsAccess(2L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), AccessMode.WRITE,
                Set.of(ResourceUsage.STORAGE)));
    }

    @Test
    void planValuesValidateTheirDomains() {
        assertThrows(IllegalArgumentException.class, () -> new PlannedResourceUse(0L,
                m_buffer_handle, ResourceRange.createBufferRange(0L, 4L), AccessMode.WRITE,
                Set.of(), Set.of(ResourceUsage.STORAGE), InitializationAction.NONE,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new PlannedPass(1L, -1, 0,
                PassExecutionDomain.COMPUTE, createPreparedPass(1L), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new PlannedPass(1L, 0, 0,
                PassExecutionDomain.COMPUTE, createPreparedPass(1L), List.of(1L)));
        assertThrows(IllegalArgumentException.class, () -> new PassDependency(1L, 1L,
                Set.of(), true));
        assertThrows(IllegalArgumentException.class, () -> new SynchronizationRequirement(0L, 0L,
                m_buffer_handle, ResourceRange.createBufferRange(0L, 4L), Set.of(), Set.of(),
                Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new ResourceLifetime(m_buffer_handle,
                -1, -1, Set.of(), false, false));
        assertThrows(IllegalArgumentException.class, () -> new ResourceLifetime(m_buffer_handle,
                1, 0, Set.of(), false, false));
        ResourceLifetime unusedExport = new ResourceLifetime(m_buffer_handle, -1, -1,
                Set.of(ResourceUsage.PRESENT), true, false);
        assertTrue(unusedExport.isExported());
        assertEquals(-1, unusedExport.getFirstExecutionOrderIndex());
        assertFalse(unusedExport.isExternallyOwned());
        assertEquals(Set.of(ResourceUsage.PRESENT), unusedExport.getRequiredUsages());
    }
}
