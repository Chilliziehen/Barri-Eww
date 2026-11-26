package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Execution.PreparePassContext;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.ResolvedPassContext;
import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.SceneSnapshot;
import BarriEww.Core.Rendering.Scene.ViewSnapshot;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/** Drives {@link UploadPassHelper} through the orchestration contract. */
class UploadPassHelperContractTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(1501L, 1L, 1L, 0L);
    private static final long m_upload_pass_identifier = 71L;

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
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false,
                m_execution_identity);
        return new SceneSnapshot(m_execution_identity, 1L, assetSnapshot,
                new BarriEww.Core.Rendering.Scene.RenderObjectSnapshot[0],
                new BarriEww.Core.Rendering.Scene.LightSnapshot[0], viewSnapshot);
    }

    private static GraphDefinition createDefinition(ResourceHandle targetHandle) {
        return new GraphDefinition(1501L, 1L,
                List.of(new RenderPassNode(m_upload_pass_identifier, "uploads",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.TRANSFER, PassSideEffect.NONE)),
                List.of(), List.of(), List.of(),
                List.of(new GraphOutputDeclaration("upload.target",
                        ResourceReference.forLeaf(targetHandle,
                                ResourceRange.createBufferRange(0L, 64L)),
                        GraphOutputKind.PERSISTENT, ResourceUsage.TRANSFER_DESTINATION)),
                m_upload_pass_identifier);
    }

    private static GraphDefinition createExternalEffectDefinition(ResourceHandle targetHandle) {
        return new GraphDefinition(1501L, 1L,
                List.of(new RenderPassNode(m_upload_pass_identifier, "uploads",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.TRANSFER, PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(),
                List.of(new GraphOutputDeclaration("upload.target",
                        ResourceReference.forLeaf(targetHandle,
                                ResourceRange.createBufferRange(0L, 64L)),
                        GraphOutputKind.PERSISTENT, ResourceUsage.TRANSFER_DESTINATION)),
                m_upload_pass_identifier);
    }

    private static BufferResourceDescription bufferDescription() {
        return new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 4L,
                CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                Set.of(ResourceUsage.TRANSFER_DESTINATION));
    }

    private static ResourceRequestBuilder createRequestBuilder(ResourceHandle targetHandle,
                                                               int uploadCount) throws Exception {
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        requestBuilder.addResource(new ResourceRequestEntry(targetHandle, 1L, 1L,
                bufferDescription(), List.of(ResourceRange.createBufferRange(0L, 64L)), List.of(),
                0L));
        for (int uploadIndex = 0; uploadIndex < uploadCount; uploadIndex++) {
            long uploadIdentifier = requestBuilder.allocateUploadIdentifier();
            requestBuilder.addUpload(new ResourceUpload(uploadIdentifier, targetHandle,
                    ResourceRange.createBufferRange(uploadIndex * 4L, 4L),
                    ResourceUploadKind.HOST_WRITE, new byte[] {1, 2, 3, 4}, 0L, 0L,
                    m_upload_pass_identifier));
        }
        return requestBuilder;
    }

    @Test
    void preparePublishesTheSealedConfigurationAndBuildsUploadTasks() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(1501L, 4);
        ResourceHandle targetHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            targetHandle = transaction.create(bufferDescription(), List.of(),
                    List.of(ResourceRange.createBufferRange(0L, 64L)));
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ResourceRequestBuilder requestBuilder = createRequestBuilder(targetHandle, 3);
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, createExternalEffectDefinition(targetHandle), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults(), 2);
        PreparePassContext prepareContext = new PreparePassContext(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults(), m_upload_pass_identifier,
                preparation.openPassEditor(m_upload_pass_identifier), requestBuilder,
                createScene(), new CancellationToken());

        helper.prepare(prepareContext);

        assertTrue(requestBuilder.isUploadPassSealed(m_upload_pass_identifier));
        assertEquals(1, prepareContext.getDrawerConfigurations().size());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        prepareContext.getEditor().finish(true, emptySelection,
                prepareContext.getDrawerConfigurations(), 3L);
        FramePlan plan = new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());

        FrameResourceView resourceView = new FrameResourceView(m_execution_identity, 1L);
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(plan, resourceView,
                RenderingLimits.createDevelopmentDefaults());
        ResolvedPassContext resolvedContext = new ResolvedPassContext(m_execution_identity, plan,
                plan.getPasses().get(0), resourceView, createScene(), new CancellationToken());
        helper.buildTasks(resolvedContext, taskBuilder);
        RenderTaskBatch batch = taskBuilder.finish();

        /* Three uploads with a chunk size of two produce two UPLOAD tasks. */
        assertEquals(2, batch.getTasks().size());
        assertEquals(2, batch.getTasks().get(0).getUploadIdentifiers().size());
        assertEquals(1, batch.getTasks().get(1).getUploadIdentifiers().size());
    }

    @Test
    void prepareRejectsAnotherPassAndBuildTasksWithoutCandidatesIsANoOp() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(1501L, 4);
        ResourceHandle targetHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            targetHandle = transaction.create(bufferDescription(), List.of(),
                    List.of(ResourceRange.createBufferRange(0L, 64L)));
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ResourceRequestBuilder requestBuilder = createRequestBuilder(targetHandle, 0);
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());

        /* A helper asks about another pass and is rejected before it touches the editor. */
        GraphPreparationTransaction mismatchPreparation = new GraphPreparationTransaction(
                m_execution_identity, createExternalEffectDefinition(targetHandle), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        PreparePassContext mismatchedContext = new PreparePassContext(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults(), m_upload_pass_identifier + 1L,
                mismatchPreparation.openPassEditor(m_upload_pass_identifier), requestBuilder,
                createScene(), new CancellationToken());
        assertThrows(RenderingOperationException.class, () -> helper.prepare(mismatchedContext));
        mismatchPreparation.close();

        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, createExternalEffectDefinition(targetHandle), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 2L, new GraphIdentityAllocator());
        PreparePassContext emptyContext = new PreparePassContext(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults(), m_upload_pass_identifier,
                preparation.openPassEditor(m_upload_pass_identifier), requestBuilder,
                createScene(), new CancellationToken());
        helper.prepare(emptyContext);
        /* No candidate means no drawer configuration and no batch. */
        assertTrue(emptyContext.getDrawerConfigurations().isEmpty());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        emptyContext.getEditor().finish(true, emptySelection, List.of(), 0L);
        FramePlan plan = new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        FrameResourceView resourceView = new FrameResourceView(m_execution_identity, 1L);
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(plan, resourceView,
                RenderingLimits.createDevelopmentDefaults());
        ResolvedPassContext resolvedContext = new ResolvedPassContext(m_execution_identity, plan,
                plan.getPasses().get(0), resourceView, createScene(), new CancellationToken());

        helper.buildTasks(resolvedContext, taskBuilder);
        FramePlan livePlan = resolvedContext.getFramePlan();
        assertEquals(1, livePlan.getPasses().size());
        /* No candidate means no batch at all, so the published batch is empty. */
        assertTrue(taskBuilder.finish().getSubmissionBatches().isEmpty());
    }
}
