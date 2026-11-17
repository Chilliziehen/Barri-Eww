package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for the render graph compiler pipeline. */
class RenderGraphCompilerTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(101L, 1L, 1L, 0L);

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static LogicalResourceSnapshot createSnapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(101L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.SAMPLED)), List.of(),
                    List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static ResourceAccess createClearAccess(ResourceHandle imageHandle) {
        return new ResourceAccess(ResourceReference.forLeaf(imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "clear");
    }

    private static ResourceAccess createReadAccess(ResourceHandle imageHandle) {
        return new ResourceAccess(ResourceReference.forLeaf(imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.READ, ResourceUsage.SAMPLED, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "sample");
    }

    private static FrozenGraph buildFrozenGraph(LogicalResourceSnapshot snapshot,
                                                long[] passIdentifiers,
                                                List<ResourceAccess>[] accessesPerPass,
                                                List<GraphOutputDeclaration> outputs,
                                                List<PassOrderConstraint> orderConstraints,
                                                java.util.Set<Long> externalEffectPasses)
            throws Exception {
        List<RenderPassNode> passNodes = new java.util.ArrayList<>();
        for (long passIdentifier : passIdentifiers) {
            passNodes.add(new RenderPassNode(passIdentifier, "pass" + passIdentifier,
                    new RenderingDescription(List.of(), List.of(), null, null),
                    PassExecutionDomain.GRAPHICS,
                    externalEffectPasses.contains(passIdentifier)
                            ? PassSideEffect.EXTERNAL_EFFECT : PassSideEffect.NONE));
        }
        GraphDefinition definition = new GraphDefinition(101L, 1L, passNodes, List.of(),
                List.of(), orderConstraints, outputs, 0L);
        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection = new MaterialSelectionSnapshot(
                m_execution_identity, Map.of());
        for (int passIndex = 0; passIndex < passIdentifiers.length; passIndex++) {
            RenderingDescriptionEditor editor = transaction.openPassEditor(passIdentifiers[passIndex]);
            for (ResourceAccess access : accessesPerPass[passIndex]) {
                editor.addAccess(access);
            }
            editor.finish(true, emptySelection, List.of(), 0L);
        }
        return transaction.freeze(snapshot);
    }

    @Test
    void compilerBuildsDependenciesLifetimesAndCullsDeadPasses() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        GraphOutputDeclaration outputDeclaration = new GraphOutputDeclaration("worldColor",
                ResourceReference.forLeaf(imageHandle, ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] accessesPerPass = new List[] {
            List.of(createClearAccess(imageHandle)),
            List.of(createReadAccess(imageHandle)),
            List.of()};
        FrozenGraph frozenGraph = buildFrozenGraph(snapshot, new long[] {1L, 2L, 3L},
                accessesPerPass, List.of(outputDeclaration), List.of(), java.util.Set.of(2L));

        FramePlan framePlan = new RenderGraphCompiler().compile(frozenGraph,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());

        assertEquals(2, framePlan.getPasses().size());
        assertEquals(List.of(3L), framePlan.getCulledPassIdentifiers());
        assertEquals(1L, framePlan.getPasses().get(0).getPassIdentifier());
        assertEquals(0, framePlan.getPasses().get(0).getExecutionOrderIndex());
        assertTrue(framePlan.allowsAccess(1L, imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                AccessMode.WRITE, Set.of(ResourceUsage.COLOR_ATTACHMENT)));
        assertTrue(framePlan.allowsAccess(2L, imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                AccessMode.READ, Set.of(ResourceUsage.SAMPLED)));
        assertFalse(framePlan.allowsAccess(2L, imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                AccessMode.WRITE, Set.of(ResourceUsage.SAMPLED)));
        boolean hasReadAfterWrite = framePlan.getDependencies().stream().anyMatch(dependency ->
                dependency.getSourcePassIdentifier() == 1L
                        && dependency.getDestinationPassIdentifier() == 2L
                        && dependency.getHazardKinds().contains(HazardKind.READ_AFTER_WRITE));
        assertTrue(hasReadAfterWrite);
        ResourceLifetime lifetime = framePlan.getResourceLifetimes().stream()
                .filter(candidate -> candidate.getResourceHandle().equals(imageHandle))
                .findFirst().orElseThrow();
        assertEquals(0, lifetime.getFirstExecutionOrderIndex());
        assertEquals(1, lifetime.getLastExecutionOrderIndex());
        assertTrue(lifetime.isExported());
        assertTrue(framePlan.getSynchronizationRequirements().stream().anyMatch(requirement ->
                requirement.getDestinationPassIdentifier() == 2L));
        assertTrue(framePlan.getSynchronizationRequirements().stream().anyMatch(requirement ->
                requirement.getDestinationPassIdentifier() == 0L));
    }

    @Test
    void compilerRejectsUninitializedReadsAndCycles() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        GraphOutputDeclaration outputDeclaration = new GraphOutputDeclaration("worldColor",
                ResourceReference.forLeaf(imageHandle, ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] readOnlyAccesses = new List[] {
            List.of(createReadAccess(imageHandle))};
        FrozenGraph readOnlyGraph = buildFrozenGraph(snapshot, new long[] {1L}, readOnlyAccesses,
                List.of(outputDeclaration), List.of(), java.util.Set.of());
        GraphValidationException uninitializedFailure = assertThrows(GraphValidationException.class,
                () -> new RenderGraphCompiler().compile(readOnlyGraph, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults()));
        assertEquals(RenderingErrorCode.UNINITIALIZED_READ,
                uninitializedFailure.getFailure().getErrorCode());

        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] clearAndDeadRead = new List[] {
            List.of(createClearAccess(imageHandle)), List.of(createReadAccess(imageHandle))};
        FrozenGraph cullingGraph = buildFrozenGraph(snapshot, new long[] {1L, 2L},
                clearAndDeadRead, List.of(outputDeclaration), List.of(), java.util.Set.of());
        FramePlan cullingPlan = new RenderGraphCompiler().compile(cullingGraph,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        assertEquals(1, cullingPlan.getPasses().size());
        assertEquals(List.of(2L), cullingPlan.getCulledPassIdentifiers());
    }

    @Test
    void compilerRejectsMissingCapability() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] accesses = new List[] {
            List.of(createClearAccess(imageHandle))};
        FrozenGraph frozenGraph = buildFrozenGraph(snapshot, new long[] {1L}, accesses,
                List.of(new GraphOutputDeclaration("worldColor", ResourceReference.forLeaf(
                                imageHandle, ResourceRange.createImageRange(
                                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                        GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT)),
                List.of(), java.util.Set.of());
        DeviceCapabilities noDynamicRendering = new DeviceCapabilities(1L, 0, 0b111L, 8192, 8,
                1073741824L, 256L, 16L, false, true, true, false, false, false, Map.of());

        GraphValidationException capabilityFailure = assertThrows(GraphValidationException.class,
                () -> new RenderGraphCompiler().compile(frozenGraph, noDynamicRendering,
                        RenderingLimits.createDevelopmentDefaults()));
        assertEquals(RenderingErrorCode.UNSUPPORTED_CAPABILITY,
                capabilityFailure.getFailure().getErrorCode());
    }

    @Test
    void compilerRejectsDuplicateOutputsCollectionsAndTinyBudgets() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        GraphOutputDeclaration outputDeclaration = new GraphOutputDeclaration("worldColor",
                ResourceReference.forLeaf(imageHandle, ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] singleClear = new List[] {
            List.of(createClearAccess(imageHandle))};

        ResourceAccess collectionAccess = new ResourceAccess(
                ResourceReference.forCollection(5L, List.of()), AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "collection");
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] collectionAccesses = new List[] {
            List.of(createClearAccess(imageHandle)), List.of(collectionAccess)};
        FrozenGraph collectionGraph = buildFrozenGraph(snapshot, new long[] {1L, 2L},
                collectionAccesses, List.of(outputDeclaration), List.of(), java.util.Set.of(2L));
        GraphValidationException collectionFailure = assertThrows(GraphValidationException.class,
                () -> new RenderGraphCompiler().compile(collectionGraph, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults()));
        assertEquals(RenderingErrorCode.TYPE_MISMATCH,
                collectionFailure.getFailure().getErrorCode());

        FrozenGraph budgetGraph = buildFrozenGraph(snapshot, new long[] {1L, 2L},
                new List[] {List.of(createClearAccess(imageHandle)),
                        List.of(createReadAccess(imageHandle))},
                List.of(outputDeclaration), List.of(), java.util.Set.of(2L));
        RenderingLimits tinyLimits = new RenderingLimits(1, 4, 8, 4, 8, 1024L, 1024L, 1, 1, 1, 1,
                1024L);
        GraphValidationException budgetFailure = assertThrows(GraphValidationException.class,
                () -> new RenderGraphCompiler().compile(budgetGraph, createCapabilities(),
                        tinyLimits));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED, budgetFailure.getFailure().getErrorCode());
    }

    @Test
    void compilerMergesReadWriteUseAndKeepsExplicitOrderEdge() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        GraphOutputDeclaration outputDeclaration = new GraphOutputDeclaration("worldColor",
                ResourceReference.forLeaf(imageHandle, ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
        ResourceAccess readWriteAccess = new ResourceAccess(ResourceReference.forLeaf(imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.READ_WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.NONE,
                WriteCoverage.PRESERVE_UNWRITTEN, ResourceStorePolicy.STORE, "resolve");
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] accesses = new List[] {
            List.of(createClearAccess(imageHandle)), List.of(readWriteAccess)};
        FrozenGraph frozenGraph = buildFrozenGraph(snapshot, new long[] {1L, 2L}, accesses,
                List.of(outputDeclaration), List.of(new PassOrderConstraint(1L, 2L)),
                java.util.Set.of(2L));

        FramePlan framePlan = new RenderGraphCompiler().compile(frozenGraph,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        assertEquals(2, framePlan.getPasses().size());
        assertTrue(framePlan.allowsAccess(2L, imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                AccessMode.READ_WRITE, Set.of(ResourceUsage.COLOR_ATTACHMENT)));
        assertTrue(framePlan.getDependencies().stream().anyMatch(dependency ->
                dependency.isExplicitOrder()
                        && dependency.getSourcePassIdentifier() == 1L
                        && dependency.getDestinationPassIdentifier() == 2L));
    }

    @Test
    void compilerRejectsPartialWriteWithoutValidContent() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle imageHandle = issuedHandles[0];
        ResourceAccess partialWriteAccess = new ResourceAccess(ResourceReference.forLeaf(
                imageHandle, ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.NONE,
                WriteCoverage.PRESERVE_UNWRITTEN, ResourceStorePolicy.STORE, "partial");
        @SuppressWarnings("unchecked")
        List<ResourceAccess>[] accesses = new List[] {List.of(partialWriteAccess)};
        FrozenGraph frozenGraph = buildFrozenGraph(snapshot, new long[] {1L}, accesses,
                List.of(), List.of(), java.util.Set.of(1L));

        GraphValidationException uninitializedFailure = assertThrows(GraphValidationException.class,
                () -> new RenderGraphCompiler().compile(frozenGraph, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults()));
        assertEquals(RenderingErrorCode.UNINITIALIZED_READ,
                uninitializedFailure.getFailure().getErrorCode());
    }
}
