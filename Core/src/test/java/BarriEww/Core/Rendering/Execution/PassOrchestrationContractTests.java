package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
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
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/** Proves the prepare/buildTasks contract is usable by a helper end to end. */
class PassOrchestrationContractTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(1001L, 1L, 1L, 0L);
    private static final long m_pass_identifier = 21L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static SceneSnapshot createScene() throws Exception {
        AssetManager assetManager = new AssetManager(Map.of(), Map.of(),
                Executors.newSingleThreadExecutor(), 4, 8, 4096, 2);
        AssetSnapshot assetSnapshot = assetManager.snapshot(List.of());
        ViewSnapshot viewSnapshot = new ViewSnapshot(1L, 1L, 16, 16,
                BarriEww.Core.Rendering.Scene.MatrixFourByFour.createIdentity(),
                BarriEww.Core.Rendering.Scene.MatrixFourByFour.createIdentity(),
                BarriEww.Core.Rendering.Scene.MatrixFourByFour.createIdentity(),
                0.0f, 0.0f, 0.0f, 0.0f, false, m_execution_identity);
        return new SceneSnapshot(m_execution_identity, 1L, assetSnapshot,
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    /** Helper that fills its pass during Prepare and appends one task during building. */
    private static final class RecordingHelper implements PassExecutionHelper {
        private PreparedDrawerConfiguration m_published_configuration;
        private int m_prepare_count;
        private int m_build_count;

        @Override
        public String getHelperTypeIdentifier() {
            return "test.recording.v1";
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
            ++m_prepare_count;
            ResourceHandle handle = RecordingHandleHolder.m_handle;
            context.getEditor().addAccess(new ResourceAccess(
                    ResourceReference.forLeaf(handle, colorRange()), AccessMode.WRITE,
                    ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                    WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "recording helper"));
            m_published_configuration = new TestDrawerConfiguration();
            context.addDrawerConfiguration(m_published_configuration);
        }

        @Override
        public void buildTasks(ResolvedPassContext context, RenderTaskBuilder taskBuilder)
                throws RenderingOperationException {
            ++m_build_count;
            long batchIdentifier = taskBuilder.beginSubmissionBatch(m_pass_identifier, 0,
                    List.of());
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment stream = arena.allocate(8L, 8L);
                taskBuilder.appendTask(batchIdentifier, RenderTaskKind.COPY, 0L, 0L,
                        stream.asReadOnly(), List.of(0), List.of());
            }
        }
    }

    private static final class RecordingHandleHolder {
        private static ResourceHandle m_handle;
    }

    private static final class TestDrawerConfiguration implements PreparedDrawerConfiguration {
        @Override
        public String getDrawerTypeIdentifier() {
            return "test.recording.drawer.v1";
        }

        @Override
        public long getImplementationRevision() {
            return 1L;
        }

        @Override
        public void validateImmutableSnapshot() {
        }
    }

    @Test
    void helperPrepareFillsTheEditorAndPublishesADrawerConfiguration() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        LogicalResourceRegistry registry = new LogicalResourceRegistry(1001L, 2);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            handles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 8, 8, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT)), List.of(), List.of());
            transaction.commit();
        }
        RecordingHandleHolder.m_handle = handles[0];
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        GraphDefinition definition = new GraphDefinition(1001L, 1L,
                List.of(new RenderPassNode(m_pass_identifier, "recorded",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.GRAPHICS, PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(), List.of(), 0L);
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        RenderingDescriptionEditor editor = preparation.openPassEditor(m_pass_identifier);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        RecordingHelper helper = new RecordingHelper();
        PreparePassContext context = new PreparePassContext(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults(), m_pass_identifier, editor,
                requestBuilder, createScene(), new CancellationToken());
        helper.prepare(context);

        assertEquals(1, helper.m_prepare_count);
        assertEquals(1, context.getDrawerConfigurations().size());
        assertTrue(context.getDrawerConfigurations().get(0) instanceof TestDrawerConfiguration);
        assertThrows(IllegalStateException.class,
                () -> context.addDrawerConfiguration(helper.m_published_configuration));

        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        editor.finish(true, emptySelection, context.getDrawerConfigurations(), 1L);
        FramePlan plan = new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());

        assertEquals(1, plan.getPasses().size());
        assertTrue(plan.allowsAccess(m_pass_identifier, handles[0], colorRange(), AccessMode.WRITE,
                Set.of(ResourceUsage.COLOR_ATTACHMENT)));

        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(plan,
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        ResolvedPassContext resolvedContext = new ResolvedPassContext(m_execution_identity, plan,
                plan.getPasses().get(0), new FrameResourceView(m_execution_identity, 1L),
                createScene(), new CancellationToken());
        helper.buildTasks(resolvedContext, taskBuilder);
        RenderTaskBatch batch = taskBuilder.finish();

        assertEquals(1, helper.m_build_count);
        assertEquals(1, batch.getTasks().size());
        assertEquals(RenderTaskKind.COPY, batch.getTasks().get(0).getTaskKind());
    }

    @Test
    void defaultContractReportsMissingImplementations() {
        PassExecutionHelper bareHelper = new PassExecutionHelper() {
            @Override
            public String getHelperTypeIdentifier() {
                return "test.bare.v1";
            }

            @Override
            public long getImplementationRevision() {
                return 1L;
            }

            @Override
            public void validatePreparedConfiguration(PreparedDrawerConfiguration configuration) {
            }
        };

        RenderingOperationException prepareFailure = assertThrows(
                RenderingOperationException.class, () -> bareHelper.prepare(null));
        assertTrue(prepareFailure.getMessage().contains("does not implement prepare"));
        RenderingOperationException buildFailure = assertThrows(
                RenderingOperationException.class, () -> bareHelper.buildTasks(null, null));
        assertTrue(buildFailure.getMessage().contains("does not implement buildTasks"));
    }
}
