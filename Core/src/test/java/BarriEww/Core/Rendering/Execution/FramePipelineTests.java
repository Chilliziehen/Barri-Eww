package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.AccessMode;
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
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.MatrixFourByFour;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/** End-to-end tests of the fixed frame pipeline driven through one coordinator. */
class FramePipelineTests {

    private static final long m_writer_pass_identifier = 31L;
    private static final long m_upload_pass_identifier = 32L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ExecutionIdentity identityOf(GraphDefinition definition, long viewIdentifier) {
        return new ExecutionIdentity(definition.getGraphIdentifier(),
                definition.getDefinitionRevision(), 1L, viewIdentifier);
    }

    private static SceneSnapshot createScene(ExecutionIdentity executionIdentity)
            throws Exception {
        AssetManager assetManager = new AssetManager(Map.of(), Map.of(),
                Executors.newSingleThreadExecutor(), 4, 8, 4096, 2);
        AssetSnapshot assetSnapshot = assetManager.snapshot(List.of());
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, 16, 16,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false,
                executionIdentity);
        return new SceneSnapshot(executionIdentity, 1L, assetSnapshot,
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    /** Records the order in which the pipeline drives the two stages. */
    private static final class OrderRecordingHelper implements PassExecutionHelper {
        private final long m_pass_identifier;
        private final List<String> m_order;
        private final ResourceHandle[] m_handle_holder;
        private final boolean m_is_upload;

        private OrderRecordingHelper(long passIdentifier, List<String> order,
                                     ResourceHandle[] handleHolder, boolean isUpload) {
            m_pass_identifier = passIdentifier;
            m_order = order;
            m_handle_holder = handleHolder;
            m_is_upload = isUpload;
        }

        @Override
        public String getHelperTypeIdentifier() {
            return "test.order.v1";
        }

        @Override
        public long getImplementationRevision() {
            return 1L;
        }

        @Override
        public void validatePreparedConfiguration(PreparedDrawerConfiguration configuration) {
            configuration.validateImmutableSnapshot();
        }

        @Override
        public void prepare(PreparePassContext context) throws RenderingOperationException {
            m_order.add("prepare:" + m_pass_identifier);
            if (m_is_upload) {
                return;
            }
            context.getEditor().addAccess(new ResourceAccess(
                    ResourceReference.forLeaf(m_handle_holder[0], colorRange()), AccessMode.WRITE,
                    ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                    WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "writer"));
        }

        @Override
        public void buildTasks(ResolvedPassContext context, RenderTaskBuilder taskBuilder)
                throws RenderingOperationException {
            m_order.add("tasks:" + m_pass_identifier);
            long batchIdentifier = taskBuilder.beginSubmissionBatch(m_pass_identifier,
                    (int) m_pass_identifier, List.of());
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment stream = arena.allocate(8L, 8L);
                taskBuilder.appendTask(batchIdentifier, RenderTaskKind.COPY, 0L, 0L,
                        stream.asReadOnly(),
                        m_is_upload ? List.of() : List.of(0), List.of());
            }
        }
    }

    @Test
    void pipelineDrivesAssetsPreparationFreezeCompileAndTaskBuildingInOrder() throws Exception {
        List<String> order = new ArrayList<>();
        GraphDefinition definition = new GraphDefinition(1101L, 1L,
                List.of(new RenderPassNode(m_upload_pass_identifier, "uploads",
                                new RenderingDescription(List.of(), List.of(), null, null),
                                PassExecutionDomain.TRANSFER, PassSideEffect.EXTERNAL_EFFECT),
                        new RenderPassNode(m_writer_pass_identifier, "writer",
                                new RenderingDescription(List.of(), List.of(), null, null),
                                PassExecutionDomain.GRAPHICS, PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(), List.of(), m_upload_pass_identifier);
        ExecutionIdentity executionIdentity = identityOf(definition, 1L);
        SceneSnapshot scene = createScene(executionIdentity);
        ResourceHandle[] handleHolder = new ResourceHandle[1];
        FrameCoordinator coordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new BarriEww.Core.Rendering.Graph
                        .GraphIdentityAllocator());
        Map<Long, PassExecutionHelper> helpers = Map.of(
                m_writer_pass_identifier, new OrderRecordingHelper(m_writer_pass_identifier, order,
                        handleHolder, false),
                m_upload_pass_identifier, new OrderRecordingHelper(m_upload_pass_identifier, order,
                        handleHolder, true));
        FramePipeline pipeline = new FramePipeline(new RenderGraphCompiler());

        FrameExecution execution = pipeline.run(coordinator, definition, scene,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(),
                new LogicalResourceRegistry(definition.getGraphIdentifier(), 4), helpers,
                (resourceTransaction, requestBuilder) -> {
                    handleHolder[0] = resourceTransaction.create(new ImageResourceDescription(
                            ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                            CommandStreamImageFormat.R8G8B8A8_UNORM, 8, 8, 1, 1, 1, 1,
                            Set.of(ResourceUsage.COLOR_ATTACHMENT)), List.of(), List.of());
                    order.add("assets");
                }, 1L);

        /* Preparation runs in CPU order with the upload producer last; the compiled plan keeps the
           definition's GPU order, so the upload producer builds its tasks first. */
        assertEquals(List.of("assets", "prepare:" + m_writer_pass_identifier,
                "prepare:" + m_upload_pass_identifier, "tasks:" + m_upload_pass_identifier,
                "tasks:" + m_writer_pass_identifier), order);
        assertEquals(FrameStage.RECORDING, execution.getStage());
        FramePlan plan = execution.getFramePlan().orElseThrow();
        assertEquals(2, plan.getPasses().size());
        assertEquals(2, execution.getTaskBatch().orElseThrow().getSubmissionBatches().size());
        assertEquals(FrameAdvanceStatus.PROGRESSED, coordinator.getAdvanceStatus(execution));
        coordinator.retire(execution);
        assertEquals(0, coordinator.getLiveExecutionCount());
    }

    @Test
    void pipelineRefusesAPassWithoutAHelper() throws Exception {
        GraphDefinition definition = new GraphDefinition(1102L, 1L,
                List.of(new RenderPassNode(m_writer_pass_identifier, "writer",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.GRAPHICS, PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(), List.of(), 0L);
        ExecutionIdentity executionIdentity = identityOf(definition, 1L);
        SceneSnapshot scene = createScene(executionIdentity);
        FrameCoordinator coordinator = new FrameCoordinator(
                RenderingLimits.createDevelopmentDefaults(), new BarriEww.Core.Rendering.Graph
                        .GraphIdentityAllocator());
        FramePipeline pipeline = new FramePipeline(new RenderGraphCompiler());

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> pipeline.run(coordinator, definition, scene, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults(),
                        new LogicalResourceRegistry(definition.getGraphIdentifier(), 4), Map.of(),
                        null, 1L));
        assertTrue(failure.getMessage().contains("pass has no execution helper"));
    }

}
