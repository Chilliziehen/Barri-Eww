package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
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

/** Unit tests for the preparation transaction and the per-pass editor. */
class PreparationTransactionTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(51L, 1L, 1L, 0L);

    private static LogicalResourceSnapshot createSnapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(51L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT)), List.of(), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static GraphDefinition createDefinition(long firstPassIdentifier,
                                                    long secondPassIdentifier) {
        AttachmentConfiguration attachmentTemplate = null;
        RenderingDescription firstDescription = new RenderingDescription(List.of(), List.of(),
                null, null);
        return new GraphDefinition(51L, 1L,
                List.of(new RenderPassNode(firstPassIdentifier, "first", firstDescription,
                                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE),
                        new RenderPassNode(secondPassIdentifier, "second", firstDescription,
                                PassExecutionDomain.COMPUTE, PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
    }

    private static GraphPreparationTransaction createTransaction(GraphDefinition definition)
            throws GraphValidationException {
        return new GraphPreparationTransaction(m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
    }

    @Test
    void editorPublishesExactlyOnePreparedPass() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        createSnapshot(issuedHandles);
        GraphDefinition definition = createDefinition(1L, 2L);
        GraphPreparationTransaction transaction = createTransaction(definition);

        RenderingDescriptionEditor editor = transaction.openPassEditor(1L);
        ResourceAccess clearAccess = new ResourceAccess(ResourceReference.forLeaf(
                issuedHandles[0], ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)), AccessMode.WRITE,
                ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR, WriteCoverage.FULL_RANGE,
                ResourceStorePolicy.STORE, "clear");
        editor.addAccess(clearAccess);
        long scopeIdentifier = editor.addRenderingScope(new PassAttachmentConfiguration(
                List.of(new AttachmentConfiguration(0, ResourceReference.forLeaf(issuedHandles[0],
                                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1,
                                        0, 1)), AttachmentLoadPolicy.CLEAR,
                        ResourceStorePolicy.STORE, new double[] {0.0, 0.0, 0.0, 1.0},
                        WriteCoverage.FULL_RANGE, false)),
                null, new RenderArea(0, 0, 16, 16)));
        PreparedPass preparedPass = editor.finish(true,
                new MaterialSelectionSnapshot(m_execution_identity, Map.of()), List.of(), 4L);

        assertEquals(1L, preparedPass.getPassIdentifier());
        assertEquals(4L, preparedPass.getEstimatedTaskCount());
        assertTrue(preparedPass.getDrawerConfigurations().isEmpty());
        assertEquals(1, preparedPass.getRenderingScopes().size());
        assertTrue(preparedPass.getRenderingDescription().getWriteResources()
                .size() >= 2);
        assertEquals(scopeIdentifier, preparedPass.getRenderingScopes().get(0)
                .getScopeIdentifier());
        transaction.validatePreparedResult(1L, preparedPass);
        assertThrows(GraphValidationException.class, () -> editor.addAccess(clearAccess));
        assertThrows(GraphValidationException.class, () -> transaction.openPassEditor(1L));
        assertThrows(GraphValidationException.class, () -> transaction.validatePreparedResult(1L,
                null));
        transaction.close();
        transaction.close();
    }

    @Test
    void freezeRequiresEveryDefinitionPassAndMatchingSnapshot() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        GraphDefinition definition = createDefinition(1L, 2L);
        GraphPreparationTransaction transaction = createTransaction(definition);
        MaterialSelectionSnapshot emptySelection = new MaterialSelectionSnapshot(
                m_execution_identity, Map.of());

        transaction.openPassEditor(1L).finish(true, emptySelection, List.of(), 0L);
        GraphValidationException unfinishedFailure = assertThrows(GraphValidationException.class,
                () -> transaction.freeze(snapshot));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                unfinishedFailure.getFailure().getErrorCode());

        transaction.openPassEditor(2L).finish(true, emptySelection, List.of(), 0L);
        LogicSnapshotMismatch:
        {
            ExecutionIdentity otherIdentity = new ExecutionIdentity(52L, 1L, 1L, 0L);
            assertThrows(GraphValidationException.class, () -> new GraphPreparationTransaction(
                    otherIdentity, definition, List.of(),
                    RenderingLimits.createDevelopmentDefaults(), 2L,
                    new GraphIdentityAllocator()).freeze(snapshot));
        }
        FrozenGraph frozenGraph = transaction.freeze(snapshot);
        assertEquals(2, frozenGraph.getPreparedPasses().size());
        assertTrue(frozenGraph.getFrozenRevision() > 0L);
        assertThrows(GraphValidationException.class, () -> transaction.openPassEditor(1L));
        transaction.close();
    }

    @Test
    void editorsEnforceOwnershipDuplicatesAndProviderRules() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        createSnapshot(issuedHandles);
        ResourceNode collection = new ResourceNode(70L, 1L, 1L, List.of());
        GraphDefinition definition = new GraphDefinition(51L, 1L,
                List.of(new RenderPassNode(1L, "provider", new RenderingDescription(List.of(),
                                List.of(), null, null), PassExecutionDomain.GRAPHICS,
                                PassSideEffect.NONE),
                        new RenderPassNode(2L, "consumer", new RenderingDescription(List.of(),
                                List.of(), null, null), PassExecutionDomain.GRAPHICS,
                                PassSideEffect.NONE)),
                List.of(collection), List.of(), List.of(), List.of(), 0L);
        GraphPreparationTransaction transaction = createTransaction(definition);

        assertThrows(GraphValidationException.class, () -> transaction.openPassEditor(9L));
        RenderingDescriptionEditor providerEditor = transaction.openPassEditor(1L);
        assertThrows(GraphValidationException.class, () -> transaction.openPassEditor(1L));
        providerEditor.replaceResourceMembers(70L, List.of());
        assertEquals(70L, providerEditor.readResourceNode(70L).getResourceNodeIdentifier());
        providerEditor.replaceResourceMembers(70L, List.of());
        assertThrows(GraphValidationException.class,
                () -> providerEditor.replaceResourceMembers(71L, List.of()));

        RenderingDescriptionEditor consumerEditor = transaction.openPassEditor(2L);
        assertThrows(GraphValidationException.class,
                () -> consumerEditor.replaceResourceMembers(70L, List.of()));
        assertThrows(GraphValidationException.class, () -> consumerEditor.readResourceNode(71L));
        assertThrows(GraphValidationException.class,
                () -> consumerEditor.addOutputDeclaration(null));
        transaction.close();
        assertFalse(transaction.hasOpenEditors());
    }

    @Test
    void foreignThreadUseIsRejected() throws Exception {
        GraphDefinition definition = createDefinition(1L, 2L);
        GraphPreparationTransaction transaction = createTransaction(definition);
        Throwable[] capturedFailure = new Throwable[1];
        Thread otherThread = new Thread(() -> {
            try {
                transaction.openPassEditor(1L);
            } catch (Throwable failure) {
                capturedFailure[0] = failure;
            }
        });
        otherThread.start();
        try {
            otherThread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        assertTrue(capturedFailure[0] instanceof IllegalStateException);
        transaction.close();
    }
}
