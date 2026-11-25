package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Execution.FrameCoordinator;
import BarriEww.Core.Rendering.Execution.FrameExecution;
import BarriEww.Core.Rendering.Execution.FramePipeline;
import BarriEww.Core.Rendering.Execution.FrameStage;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/** Drives the clear helper through the real pipeline: prepare, freeze, compile, scope-only tasks. */
class ClearPassHelperPipelineTests {

    private static final int m_width = 16;
    private static final int m_height = 16;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ClearGraphConfiguration createConfiguration() {
        return new ClearGraphConfiguration(m_width, m_height,
                new double[] {0.25, 0.5, 0.75, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "clear.readback", (long) m_width * m_height * 4L);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRange depthRange() {
        return ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1);
    }

    @Test
    void clearHelperPreparesAScopeAndPublishesAScopeOnlyBatch() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(1201L, 4);
        ResourceHandle colorHandle;
        ResourceHandle depthHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            colorHandle = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE,
                            ResourceUsage.PRESENT)), List.of(), List.of());
            depthHandle = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)), List.of(), List.of());
            transaction.commit();
        }
        ClearGraphConfiguration configuration = createConfiguration();
        GraphDefinition definition = RenderingGraphFactory.createClearGraph(1201L, 1L,
                configuration, colorHandle, colorRange(), depthHandle, depthRange(),
                new GraphIdentityAllocator());
        long clearPassIdentifier = definition.getPassNodes().get(0).getPassIdentifier();
        ExecutionIdentity executionIdentity = new ExecutionIdentity(1201L, 1L, 1L, 1L);
        AssetManager assetManager = new AssetManager(Map.of(), Map.of(),
                Executors.newSingleThreadExecutor(), 4, 8, 4096, 2);
        AssetSnapshot assetSnapshot = assetManager.snapshot(List.of());
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, m_width, m_height,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false,
                executionIdentity);
        SceneSnapshot scene = new SceneSnapshot(executionIdentity, 1L, assetSnapshot,
                new RenderObjectSnapshot[0], new LightSnapshot[0], viewSnapshot);

        FrameCoordinator coordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new GraphIdentityAllocator());
        ClearPassHelper helper = new ClearPassHelper(clearPassIdentifier, configuration,
                RenderingLimits.createDevelopmentDefaults(), colorHandle, colorRange(),
                depthHandle, depthRange());
        FramePipeline pipeline = new FramePipeline(new RenderGraphCompiler());

        FrameExecution execution = pipeline.run(coordinator, definition, scene,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(), registry,
                Map.of(clearPassIdentifier, helper), null, 1L);

        assertEquals(FrameStage.RECORDING, execution.getStage());
        FramePlan plan = execution.getFramePlan().orElseThrow();
        assertEquals(1, plan.getPasses().size());
        assertEquals(1, plan.getPasses().get(0).getPreparedPass().getRenderingScopes().size());
        assertEquals(m_width, plan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                .getAttachmentConfiguration().getRenderArea().orElseThrow().getWidth());
        var batch = execution.getTaskBatch().orElseThrow();
        assertTrue(batch.getTasks().isEmpty());
        assertEquals(1, batch.getSubmissionBatches().size());
        assertTrue(batch.getSubmissionBatches().get(0).isScopeOnly());
        coordinator.retire(execution);
    }

    @Test
    void clearHelperRejectsAPartialAttachmentPair() {
        assertThrows(IllegalArgumentException.class, () -> new ClearPassHelper(5L,
                createConfiguration(), RenderingLimits.createDevelopmentDefaults(), null,
                colorRange(), null, null));
    }
}
