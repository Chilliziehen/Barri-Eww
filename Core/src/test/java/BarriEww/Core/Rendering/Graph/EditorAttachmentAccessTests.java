package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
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
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for editor attachment access generation and template replacement. */
class EditorAttachmentAccessTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(61L, 1L, 1L, 0L);

    private static LogicalResourceSnapshot createSnapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(61L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.DEPTH_STENCIL_ATTACHMENT)),
                    List.of(), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static GraphPreparationTransaction createTransaction(long passIdentifier)
            throws GraphValidationException {
        GraphDefinition definition = new GraphDefinition(61L, 1L,
                List.of(new RenderPassNode(passIdentifier, "pass", new RenderingDescription(
                        List.of(), List.of(), null, null), PassExecutionDomain.GRAPHICS,
                        PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
        return new GraphPreparationTransaction(m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
    }

    private static AttachmentConfiguration createColorAttachment(ResourceHandle imageHandle,
                                                                 AttachmentLoadPolicy loadPolicy) {
        return new AttachmentConfiguration(0, ResourceReference.forLeaf(imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                loadPolicy, ResourceStorePolicy.STORE,
                loadPolicy == AttachmentLoadPolicy.CLEAR
                        ? new double[] {0.0, 0.0, 0.0, 1.0} : new double[] {},
                WriteCoverage.FULL_RANGE, false);
    }

    @Test
    void attachmentLoadPoliciesGenerateTheDocumentedAccesses() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        createSnapshot(issuedHandles);
        GraphPreparationTransaction transaction = createTransaction(1L);
        RenderingDescriptionEditor editor = transaction.openPassEditor(1L);

        editor.setAttachments(new PassAttachmentConfiguration(
                List.of(createColorAttachment(issuedHandles[0], AttachmentLoadPolicy.LOAD)),
                new AttachmentConfiguration(-1, ResourceReference.forLeaf(issuedHandles[0],
                        ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0,
                                1)), AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                        new double[] {}, WriteCoverage.NO_DEFINED_CONTENT, true),
                new RenderArea(0, 0, 16, 16)));
        editor.addRenderingScope(new PassAttachmentConfiguration(
                List.of(createColorAttachment(issuedHandles[0], AttachmentLoadPolicy.DISCARD)),
                null, new RenderArea(0, 0, 16, 16)));
        MaterialSelectionSnapshot emptySelection = new MaterialSelectionSnapshot(
                m_execution_identity, Map.of());
        PreparedPass preparedPass = editor.finish(true, emptySelection, List.of(
                new PreparedDrawerConfiguration() {
                    @Override
                    public String getDrawerTypeIdentifier() {
                        return "dev.barrieww.drawer";
                    }

                    @Override
                    public long getImplementationRevision() {
                        return 1L;
                    }

                    @Override
                    public void validateImmutableSnapshot() {
                    }
                }), 2L);

        List<ResourceAccess> readAccesses = preparedPass.getRenderingDescription()
                .getReadResources();
        List<ResourceAccess> writeAccesses = preparedPass.getRenderingDescription()
                .getWriteResources();
        assertTrue(readAccesses.stream().anyMatch(access ->
                access.getAccessMode() == AccessMode.READ
                || access.getAccessMode() == AccessMode.READ_WRITE));
        assertTrue(writeAccesses.stream().anyMatch(access ->
                access.getInitializationAction() == InitializationAction.DISCARD));
        assertEquals(1, preparedPass.getDrawerConfigurations().size());
        transaction.close();
    }

    @Test
    void clearingAccessesAndAttachmentsKeepsScopesConsistent() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        createSnapshot(issuedHandles);
        GraphPreparationTransaction transaction = createTransaction(1L);
        RenderingDescriptionEditor editor = transaction.openPassEditor(1L);

        ResourceAccess readAccess = new ResourceAccess(ResourceReference.forLeaf(
                issuedHandles[0], ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)), AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "sample");
        editor.addAccess(readAccess);
        editor.clearAccesses();
        editor.setAttachments(new PassAttachmentConfiguration(
                List.of(createColorAttachment(issuedHandles[0], AttachmentLoadPolicy.CLEAR)), null,
                new RenderArea(0, 0, 16, 16)));
        editor.setAttachments(null);
        editor.addOutputDeclaration(new GraphOutputDeclaration("historyColor",
                ResourceReference.forLeaf(issuedHandles[0], ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PERSISTENT, ResourceUsage.STORAGE));
        assertThrows(GraphValidationException.class, () -> editor.addOutputDeclaration(
                new GraphOutputDeclaration("historyColor", ResourceReference.forLeaf(
                        issuedHandles[0], ResourceRange.createImageRange(
                                ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                        GraphOutputKind.PERSISTENT, ResourceUsage.STORAGE)));
        assertThrows(GraphValidationException.class, () -> editor.addRenderingScope(
                new PassAttachmentConfiguration(List.of(), null, null)));
        assertThrows(IllegalStateException.class, editor::getFinishedResult);

        PreparedPass preparedPass = editor.finish(false,
                new MaterialSelectionSnapshot(m_execution_identity, Map.of()), List.of(), 0L);
        assertTrue(preparedPass.getRenderingScopes().isEmpty());
        assertEquals(1, preparedPass.getOutputDeclarations().size());
        assertEquals(preparedPass, editor.getFinishedResult());
        transaction.close();
        assertThrows(GraphValidationException.class, () -> editor.addAccess(readAccess));
    }
}
