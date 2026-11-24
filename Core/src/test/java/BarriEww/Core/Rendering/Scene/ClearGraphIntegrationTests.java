package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.FrozenGraph;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.PreparedRenderingScope;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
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

/** Integration tests of the minimal dynamic clear graph: definition, prepare, freeze, compile. */
class ClearGraphIntegrationTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(301L, 1L, 1L, 0L);
    private static final int m_width = 16;
    private static final int m_height = 16;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ClearGraphConfiguration createConfiguration(int width, int height,
                                                              double red) {
        return new ClearGraphConfiguration(width, height, new double[] {red, 0.25, 0.5, 1.0},
                1.0f, 0, CommandStreamImageFormat.R8G8B8A8_UNORM,
                CommandStreamImageFormat.D32_FLOAT, "clear.readback",
                (long) width * height * 4L);
    }

    private static LogicalResourceSnapshot createSnapshot(int width, int height,
                                                          ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(301L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, width, height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE,
                            ResourceUsage.PRESENT)), List.of(), List.of());
            issuedHandles[1] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.D32_FLOAT, width, height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)), List.of(), List.of());
            issuedHandles[2] = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, (long) width * height * 4L, 4L,
                    CommandStreamBufferMemoryKind.HOST_VISIBLE_READBACK,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION, ResourceUsage.HOST_READ)),
                    List.of(), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRange depthRange() {
        return ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1);
    }

    private static FramePlan compileClearGraph(GraphDefinition definition,
                                               LogicalResourceSnapshot snapshot,
                                               ClearGraphConfiguration configuration,
                                               ResourceHandle colorHandle,
                                               ResourceHandle depthHandle) throws Exception {
        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        RenderingDescriptionEditor clearEditor =
                transaction.openPassEditor(definition.getPassNodes().get(0).getPassIdentifier());
        ClearPassHelper.declareClearPass(clearEditor, configuration, colorHandle, colorRange(),
                depthHandle, depthRange());
        clearEditor.finish(true, emptySelection, List.of(), 1L);
        RenderingDescriptionEditor readbackEditor = transaction.openPassEditor(
                definition.getPassNodes().get(1).getPassIdentifier());
        readbackEditor.finish(true, emptySelection, List.of(), 1L);
        FrozenGraph frozenGraph = transaction.freeze(snapshot);
        return new RenderGraphCompiler().compile(frozenGraph, createCapabilities(),
                RenderingLimits.createDevelopmentDefaults());
    }

    @Test
    void emptySceneStillClearsAndKeepsTheReadbackProducer() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[3];
        LogicalResourceSnapshot snapshot = createSnapshot(m_width, m_height, handles);
        ClearGraphConfiguration configuration = createConfiguration(m_width, m_height, 0.5);
        GraphIdentityAllocator allocator = new GraphIdentityAllocator();
        GraphDefinition definition = RenderingGraphFactory.createClearGraph(301L, 1L, configuration,
                handles[0], colorRange(), handles[1], depthRange(), handles[2],
                ResourceRange.createBufferRange(0L, (long) m_width * m_height * 4L), allocator);

        FramePlan plan = compileClearGraph(definition, snapshot, configuration, handles[0],
                handles[1]);

        assertEquals(2, plan.getPasses().size());
        assertTrue(plan.getCulledPassIdentifiers().isEmpty());
        PlannedPass clearPass = plan.getPasses().get(0);
        assertEquals(PassExecutionDomain.GRAPHICS, clearPass.getExecutionDomain());
        assertTrue(plan.allowsAccess(clearPass.getPassIdentifier(), handles[0], colorRange(),
                AccessMode.WRITE, Set.of(ResourceUsage.COLOR_ATTACHMENT)));
        assertTrue(plan.allowsAccess(clearPass.getPassIdentifier(), handles[1], depthRange(),
                AccessMode.WRITE, Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)));

        PreparedRenderingScope scope =
                clearPass.getPreparedPass().getRenderingScopes().get(0);
        AttachmentConfiguration colorAttachment =
                scope.getAttachmentConfiguration().getColorAttachments().get(0);
        assertEquals(0, colorAttachment.getColorAttachmentSlot());
        assertEquals(AttachmentLoadPolicy.CLEAR, colorAttachment.getLoadPolicy());
        assertArrayEquals(configuration.getClearColor(), colorAttachment.getClearValues());
        AttachmentConfiguration depthAttachment =
                scope.getAttachmentConfiguration().getDepthStencilAttachment().orElseThrow();
        assertTrue(depthAttachment.isDepthStencilSlot());
        assertEquals(AttachmentLoadPolicy.CLEAR, depthAttachment.getLoadPolicy());
        assertArrayEquals(new double[] {configuration.getClearDepth(),
                configuration.getClearStencil()}, depthAttachment.getClearValues());
        assertEquals(m_width,
                scope.getAttachmentConfiguration().getRenderArea().orElseThrow().getWidth());

        PlannedPass readbackPass = plan.getPasses().get(1);
        assertEquals(PassExecutionDomain.TRANSFER, readbackPass.getExecutionDomain());
        assertTrue(plan.allowsAccess(readbackPass.getPassIdentifier(), handles[0], colorRange(),
                AccessMode.READ, Set.of(ResourceUsage.TRANSFER_SOURCE)));
        assertTrue(plan.allowsAccess(readbackPass.getPassIdentifier(), handles[2],
                ResourceRange.createBufferRange(0L, (long) m_width * m_height * 4L),
                AccessMode.WRITE, Set.of(ResourceUsage.TRANSFER_DESTINATION)));
        assertTrue(readbackPass.getIncomingPassIdentifiers()
                .contains(clearPass.getPassIdentifier()));

        assertEquals(2, plan.getOutputDeclarations().size());
        GraphOutputDeclaration readbackOutput = plan.getOutputDeclarations().stream()
                .filter(declaration -> declaration.getOutputKind() == GraphOutputKind.READBACK)
                .findFirst().orElseThrow();
        assertEquals(configuration.getReadbackOutputName(), readbackOutput.getOutputName());
        assertEquals(ResourceUsage.HOST_READ, readbackOutput.getFinalUsage());
        assertTrue(plan.getOutputDeclarations().stream().anyMatch(declaration ->
                declaration.getOutputKind() == GraphOutputKind.PRESENTATION
                        && declaration.getFinalUsage() == ResourceUsage.PRESENT));
    }

    @Test
    void changedExtentProducesANewPlanWhileTheOldFrozenGraphStillCompiles() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[3];
        LogicalResourceSnapshot snapshot = createSnapshot(m_width, m_height, handles);
        GraphIdentityAllocator allocator = new GraphIdentityAllocator();
        GraphDefinition firstDefinition = RenderingGraphFactory.createClearGraph(301L, 1L,
                createConfiguration(m_width, m_height, 0.5), handles[0], colorRange(), handles[1],
                depthRange(), handles[2],
                ResourceRange.createBufferRange(0L, (long) m_width * m_height * 4L), allocator);
        FramePlan firstPlan = compileClearGraph(firstDefinition, snapshot,
                createConfiguration(m_width, m_height, 0.5), handles[0], handles[1]);

        GraphDefinition secondDefinition = RenderingGraphFactory.createClearGraph(301L, 2L,
                createConfiguration(m_width / 2, m_height / 2, 0.75), handles[0], colorRange(),
                handles[1], depthRange(), handles[2],
                ResourceRange.createBufferRange(0L, (long) m_width * m_height * 4L), allocator);
        FramePlan secondPlan = compileClearGraph(secondDefinition, snapshot,
                createConfiguration(m_width / 2, m_height / 2, 0.75), handles[0], handles[1]);

        assertEquals(1L, firstDefinition.getDefinitionRevision());
        assertEquals(2L, secondDefinition.getDefinitionRevision());
        assertNotEquals(firstDefinition.getPassNodes().get(0).getPassIdentifier(),
                secondDefinition.getPassNodes().get(0).getPassIdentifier());
        assertArrayEquals(new double[] {0.5, 0.25, 0.5, 1.0},
                firstPlan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                        .getAttachmentConfiguration().getColorAttachments().get(0)
                        .getClearValues());
        assertArrayEquals(new double[] {0.75, 0.25, 0.5, 1.0},
                secondPlan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                        .getAttachmentConfiguration().getColorAttachments().get(0)
                        .getClearValues());
        assertEquals(m_width / 2,
                secondPlan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                        .getAttachmentConfiguration().getRenderArea().orElseThrow().getWidth());
    }

    @Test
    void configurationAndHelperRejectInconsistentValues() {
        assertThrows(IllegalArgumentException.class, () -> new ClearGraphConfiguration(
                0, m_height, new double[] {0.0, 0.0, 0.0, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "out", 16L));
        assertThrows(IllegalArgumentException.class, () -> new ClearGraphConfiguration(
                m_width, m_height, new double[] {0.0, 0.0, 0.0, 1.0}, 1.5f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "out", (long) m_width * m_height * 4L));
        assertThrows(IllegalArgumentException.class, () -> new ClearGraphConfiguration(
                m_width, m_height, new double[] {0.0, 0.0, 0.0, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.D32_FLOAT, CommandStreamImageFormat.D32_FLOAT, "out",
                (long) m_width * m_height * 4L));
        assertThrows(IllegalArgumentException.class, () -> new ClearGraphConfiguration(
                m_width, m_height, new double[] {0.0, 0.0, 0.0, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "out", 15L));

        ClearGraphConfiguration configuration = createConfiguration(m_width, m_height, 0.5);
        ClearPassHelper helper = new ClearPassHelper(5L, configuration,
                RenderingLimits.createDevelopmentDefaults());
        assertEquals(ClearPassHelper.m_helper_type_identifier,
                helper.getHelperTypeIdentifier());
        assertEquals(ClearPassHelper.m_implementation_revision,
                helper.getImplementationRevision());
        assertThrows(IllegalArgumentException.class, () -> new ClearPassHelper(0L, configuration,
                RenderingLimits.createDevelopmentDefaults()));
        assertFalse(helper.getConfiguration().getReadbackOutputName().isBlank());
    }

    @Test
    void drawerConfigurationExposesTheClearScopeAndValidatesItsSnapshot() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[3];
        createSnapshot(m_width, m_height, handles);
        ClearGraphConfiguration configuration = createConfiguration(m_width, m_height, 0.25);
        ClearDrawerConfiguration drawerConfiguration = new ClearDrawerConfiguration(handles[0],
                handles[1], colorRange(), depthRange(), configuration.getClearColor(),
                configuration.getClearDepth(), configuration.getClearStencil(),
                configuration.getWidth(), configuration.getHeight());

        assertArrayEquals(configuration.getClearColor(), drawerConfiguration.getClearColor());
        assertEquals(configuration.getClearDepth(), drawerConfiguration.getClearDepth());
        assertEquals(configuration.getClearStencil(), drawerConfiguration.getClearStencil());
        assertEquals(m_width, drawerConfiguration.getWidth());
        assertEquals(m_height, drawerConfiguration.getHeight());
        assertEquals(handles[0], drawerConfiguration.getColorAttachment());
        assertEquals(handles[1], drawerConfiguration.getDepthAttachment());
        assertEquals(colorRange(), drawerConfiguration.getColorRange());
        assertEquals(depthRange(), drawerConfiguration.getDepthRange());
        assertEquals(ClearDrawerConfiguration.m_drawer_type_identifier,
                drawerConfiguration.getDrawerTypeIdentifier());
        assertEquals(ClearDrawerConfiguration.m_implementation_revision,
                drawerConfiguration.getImplementationRevision());
        drawerConfiguration.validateImmutableSnapshot();

        ClearPassHelper helper = new ClearPassHelper(11L, configuration,
                RenderingLimits.createDevelopmentDefaults());
        helper.validatePreparedConfiguration(drawerConfiguration);
        assertThrows(IllegalStateException.class, () -> helper.validatePreparedConfiguration(
                new BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration() {
                    @Override
                    public String getDrawerTypeIdentifier() {
                        return "builtin.other.v1";
                    }

                    @Override
                    public long getImplementationRevision() {
                        return 1L;
                    }

                    @Override
                    public void validateImmutableSnapshot() {
                    }
                }));
        assertThrows(IllegalArgumentException.class, () -> new ClearDrawerConfiguration(handles[0],
                handles[1], colorRange(), depthRange(), new double[] {0.0, 0.0, 0.0}, 1.0f, 0,
                m_width, m_height));
        assertThrows(IllegalArgumentException.class, () -> new ClearDrawerConfiguration(handles[0],
                handles[1], colorRange(), depthRange(), configuration.getClearColor(), 1.0f, 300,
                m_width, m_height));
        assertThrows(IllegalStateException.class, () -> new ClearDrawerConfiguration(handles[2],
                handles[1], ResourceRange.createBufferRange(0L, 4L), depthRange(),
                configuration.getClearColor(), configuration.getClearDepth(),
                configuration.getClearStencil(), m_width, m_height)
                .validateImmutableSnapshot());
    }
}
