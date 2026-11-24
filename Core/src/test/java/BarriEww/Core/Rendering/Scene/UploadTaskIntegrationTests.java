package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Execution.RenderTask;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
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
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Integration tests of the upload producer's task bridge: sealed uploads reach UPLOAD tasks. */
class UploadTaskIntegrationTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(402L, 1L, 1L, 0L);
    private static final long m_upload_pass_identifier = 9L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static LogicalResourceSnapshot createSnapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(402L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, 64L, 4L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION)), List.of(), List.of());
            if (issuedHandles.length > 1) {
                issuedHandles[1] = transaction.create(new BufferResourceDescription(
                        ResourceOwnership.TRANSIENT, 64L, 4L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)), List.of(), List.of());
            }
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static GraphDefinition createDefinition(ResourceHandle targetHandle) {
        return new GraphDefinition(402L, 1L,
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

    private static ResourceUpload createUpload(ResourceRequestBuilder builder,
                                               ResourceHandle targetHandle, byte[] bytes,
                                               long byteOffset) throws Exception {
        long uploadIdentifier = builder.allocateUploadIdentifier();
        return new ResourceUpload(uploadIdentifier, targetHandle,
                ResourceRange.createBufferRange(byteOffset, bytes.length),
                ResourceUploadKind.HOST_WRITE, bytes, 0L, 0L, m_upload_pass_identifier);
    }

    private static void addTargetEntry(ResourceRequestBuilder builder, ResourceHandle handle)
            throws Exception {
        builder.addResource(new ResourceRequestEntry(handle, 1L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 4L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(), List.of(), 0L));
    }

    @Test
    void sealedUploadsBecomeChunkedUploadTasksWithoutCommandStreams() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(handles);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        addTargetEntry(requestBuilder, handles[0]);
        ResourceUpload first = createUpload(requestBuilder, handles[0],
                new byte[] {1, 1, 1, 1}, 0L);
        ResourceUpload second = createUpload(requestBuilder, handles[0],
                new byte[] {2, 2, 2, 2}, 4L);
        ResourceUpload third = createUpload(requestBuilder, handles[0],
                new byte[] {3, 3, 3, 3}, 8L);
        requestBuilder.addUpload(first);
        requestBuilder.addUpload(second);
        requestBuilder.addUpload(third);

        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, createDefinition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        RenderingDescriptionEditor editor =
                transaction.openPassEditor(m_upload_pass_identifier);
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());
        UploadDrawerConfiguration configuration = helper.declareUploadWrites(editor,
                requestBuilder);
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        editor.finish(true, emptySelection, List.of(configuration), 3L);
        FramePlan plan = new RenderGraphCompiler().compile(transaction.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());

        UploadDrawer drawer = new UploadDrawer(2);
        assertEquals(2, drawer.getMaximumUploadsPerTask());
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(plan,
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = taskBuilder.beginSubmissionBatch(m_upload_pass_identifier, 0,
                List.of());
        List<ResourceUpload> sealedUploads = requestBuilder.getUploadsForPass(
                m_upload_pass_identifier);
        int appendedTaskCount = drawer.appendUploadTasks(plan, m_upload_pass_identifier,
                sealedUploads, taskBuilder, batchIdentifier, 0L, List.of());
        RenderTaskBatch batch = taskBuilder.finish();

        assertEquals(2, appendedTaskCount);
        assertEquals(2, batch.getTasks().size());
        RenderTask firstTask = batch.getTasks().get(0);
        assertEquals(RenderTaskKind.UPLOAD, firstTask.getTaskKind());
        assertEquals(-1, firstTask.getCommandStreamIndex());
        assertEquals(List.of(first.getUploadIdentifier(), second.getUploadIdentifier()),
                firstTask.getUploadIdentifiers());
        assertEquals(0L, firstTask.getRenderingScopeIdentifier());
        assertFalse(firstTask.getResourceUseIndices().isEmpty());
        RenderTask secondTask = batch.getTasks().get(1);
        assertEquals(List.of(third.getUploadIdentifier()),
                secondTask.getUploadIdentifiers());
        assertEquals(1L, secondTask.getExecutionOrderKey());
        assertFalse(secondTask.getResourceUseIndices().isEmpty());
        java.util.Set<Integer> coveredUseIndices = new java.util.TreeSet<>();
        for (RenderTask task : batch.getTasks()) {
            for (Integer useIndex : task.getResourceUseIndices()) {
                BarriEww.Core.Rendering.Graph.PlannedResourceUse use =
                        plan.getResourceUses().get(useIndex);
                assertEquals(m_upload_pass_identifier, use.getPassIdentifier());
                assertEquals(handles[0], use.getResourceHandle());
                coveredUseIndices.add(useIndex);
            }
        }
        assertEquals(plan.getResourceUses().size(), coveredUseIndices.size());
    }

    @Test
    void drawerRefusesAnUploadWithoutAFrozenWriteUse() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[2];
        LogicalResourceSnapshot snapshot = createSnapshot(handles);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        addTargetEntry(requestBuilder, handles[0]);
        ResourceUpload declaredUpload = createUpload(requestBuilder, handles[0],
                new byte[] {4, 4, 4, 4}, 0L);
        requestBuilder.addUpload(declaredUpload);

        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, createDefinition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        RenderingDescriptionEditor editor =
                transaction.openPassEditor(m_upload_pass_identifier);
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());
        UploadDrawerConfiguration configuration = helper.declareUploadWrites(editor,
                requestBuilder);
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        editor.finish(true, emptySelection, List.of(configuration), 1L);
        FramePlan plan = new RenderGraphCompiler().compile(transaction.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        assertEquals(1, plan.getResourceUses().size());

        ResourceUpload foreignUpload = new ResourceUpload(999L, handles[1],
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.HOST_WRITE,
                new byte[] {6, 6, 6, 6}, 0L, 0L, m_upload_pass_identifier);
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(plan,
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = taskBuilder.beginSubmissionBatch(m_upload_pass_identifier, 0,
                List.of());
        UploadDrawer drawer = new UploadDrawer(2);
        assertThrows(RenderingOperationException.class, () -> drawer.appendUploadTasks(plan,
                m_upload_pass_identifier, List.of(declaredUpload, foreignUpload), taskBuilder,
                batchIdentifier, 0L, List.of()));
        taskBuilder.close();
    }
}
