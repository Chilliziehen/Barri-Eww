package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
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

/** Unit tests of the explicit upload producer: candidate listing, sealing and conflict rules. */
class UploadPassTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(401L, 1L, 1L, 0L);
    private static final long m_upload_pass_identifier = 7L;

    private static GraphDefinition definition(ResourceHandle targetHandle) {
        return new GraphDefinition(401L, 1L,
                List.of(new RenderPassNode(m_upload_pass_identifier, "uploads",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.TRANSFER, PassSideEffect.NONE)),
                List.of(), List.of(), List.of(),
                List.of(new BarriEww.Core.Rendering.Graph.GraphOutputDeclaration(
                        "upload.target", BarriEww.Core.Rendering.Graph.ResourceReference.forLeaf(
                                targetHandle, ResourceRange.createBufferRange(0L, 64L)),
                        BarriEww.Core.Rendering.Graph.GraphOutputKind.PERSISTENT,
                        ResourceUsage.TRANSFER_DESTINATION)),
                m_upload_pass_identifier);
    }

    private static LogicalResourceSnapshot snapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(401L, 2);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, 64L, 4L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION)), List.of(), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static void addTargetEntry(ResourceRequestBuilder builder, ResourceHandle handle)
            throws Exception {
        builder.addResource(new ResourceRequestEntry(handle, 1L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 4L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(), List.of(), 0L));
    }

    private static ResourceUpload uploadOf(ResourceRequestBuilder builder, ResourceHandle handle,
                                           byte[] bytes, long byteOffset) throws Exception {
        long uploadIdentifier = builder.allocateUploadIdentifier();
        return new ResourceUpload(uploadIdentifier, handle,
                ResourceRange.createBufferRange(byteOffset, bytes.length),
                ResourceUploadKind.HOST_WRITE, bytes, 0L, 0L, m_upload_pass_identifier);
    }

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ResourceRequestBuilder newBuilder() {
        return new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
    }

    @Test
    void sealedPassListsItsUploadsAndRejectsLateCandidates() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        snapshot(handles);
        ResourceRequestBuilder builder = newBuilder();
        addTargetEntry(builder, handles[0]);
        ResourceUpload upload = uploadOf(builder, handles[0], new byte[] {1, 2, 3, 4}, 0L);
        long otherPassIdentifier = m_upload_pass_identifier + 1L;
        ResourceUpload otherPassUpload = new ResourceUpload(builder.allocateUploadIdentifier(),
                handles[0], ResourceRange.createBufferRange(8L, 4L), ResourceUploadKind.HOST_WRITE,
                new byte[] {9, 9, 9, 9}, 0L, 0L, otherPassIdentifier);
        builder.addUpload(upload);
        builder.addUpload(otherPassUpload);

        assertEquals(List.of(upload), builder.getUploadsForPass(m_upload_pass_identifier));
        assertEquals(List.of(otherPassUpload), builder.getUploadsForPass(otherPassIdentifier));
        assertFalse(builder.isUploadPassSealed(m_upload_pass_identifier));

        ResourceUpload lateUpload = new ResourceUpload(builder.allocateUploadIdentifier(),
                handles[0], ResourceRange.createBufferRange(16L, 4L),
                ResourceUploadKind.HOST_WRITE, new byte[] {5, 5, 5, 5}, 0L, 0L,
                m_upload_pass_identifier);
        builder.sealUploadPass(m_upload_pass_identifier);
        assertTrue(builder.isUploadPassSealed(m_upload_pass_identifier));
        assertThrows(RenderingOperationException.class, () -> builder.addUpload(lateUpload));
        assertFalse(builder.isFinished());
    }

    @Test
    void helperDeclaresWritesSealsAndDropsTheIdenticalDuplicate() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        LogicalResourceSnapshot resourceSnapshot = snapshot(handles);
        ResourceRequestBuilder builder = newBuilder();
        addTargetEntry(builder, handles[0]);
        byte[] payload = new byte[] {7, 7, 7, 7};
        ResourceUpload first = uploadOf(builder, handles[0], payload, 0L);
        ResourceUpload duplicate = uploadOf(builder, handles[0], payload.clone(), 0L);
        builder.addUpload(first);
        builder.addUpload(duplicate);

        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, definition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        RenderingDescriptionEditor editor = transaction.openPassEditor(m_upload_pass_identifier);
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());
        UploadDrawerConfiguration configuration = helper.declareUploadWrites(editor, builder);

        assertEquals(1, configuration.getUploadCount());
        assertEquals(List.of(first.getUploadIdentifier()), configuration.getUploadIdentifiers());
        assertEquals(4L, configuration.getTotalByteCount());
        assertEquals(1, configuration.getDestinationAccesses().size());
        assertEquals(ResourceUsage.HOST_WRITE,
                configuration.getDestinationAccesses().get(0).getUsage());
        assertTrue(builder.isUploadPassSealed(m_upload_pass_identifier));
        assertEquals(UploadPassHelper.m_helper_type_identifier,
                helper.getHelperTypeIdentifier());
        assertEquals(UploadPassHelper.m_implementation_revision,
                helper.getImplementationRevision());
        helper.validatePreparedConfiguration(configuration);
        assertThrows(IllegalStateException.class, () -> helper.validatePreparedConfiguration(
                new BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration() {
                    @Override
                    public String getDrawerTypeIdentifier() {
                        return "builtin.clear.drawer.v1";
                    }

                    @Override
                    public long getImplementationRevision() {
                        return 1L;
                    }

                    @Override
                    public void validateImmutableSnapshot() {
                    }
                }));
        assertThrows(IllegalArgumentException.class,
                () -> new UploadDrawerConfiguration(List.of(1L, 1L), List.of(), 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new UploadDrawerConfiguration(List.of(0L), List.of(), 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new UploadDrawerConfiguration(List.of(), List.of(), -1L));
        assertThrows(IllegalArgumentException.class, () -> new UploadPassHelper(0L,
                RenderingLimits.createDevelopmentDefaults()));
        assertThrows(IllegalArgumentException.class, () -> new UploadDrawer(0));

        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        editor.finish(true, emptySelection, List.of(configuration), 1L);
        FramePlan plan = new RenderGraphCompiler().compile(transaction.freeze(resourceSnapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        assertEquals(1, plan.getPasses().size());
        assertTrue(plan.allowsAccess(m_upload_pass_identifier, handles[0],
                ResourceRange.createBufferRange(0L, 4L), AccessMode.WRITE,
                Set.of(ResourceUsage.HOST_WRITE)));
    }

    @Test
    void overlappingProducersWithDifferentContentAreRejected() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        snapshot(handles);
        ResourceRequestBuilder builder = newBuilder();
        addTargetEntry(builder, handles[0]);
        builder.addUpload(uploadOf(builder, handles[0], new byte[] {1, 2, 3, 4}, 0L));
        builder.addUpload(uploadOf(builder, handles[0], new byte[] {8, 7, 6, 5}, 2L));

        GraphPreparationTransaction transaction = new GraphPreparationTransaction(
                m_execution_identity, definition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        RenderingDescriptionEditor editor = transaction.openPassEditor(m_upload_pass_identifier);
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());
        assertThrows(RenderingOperationException.class,
                () -> helper.declareUploadWrites(editor, builder));
        assertFalse(builder.isUploadPassSealed(m_upload_pass_identifier));
        transaction.close();
    }

    @Test
    void sealedHelperRefusesASecondDeclaration() throws Exception {
        ResourceHandle[] handles = new ResourceHandle[1];
        snapshot(handles);
        ResourceRequestBuilder builder = newBuilder();
        addTargetEntry(builder, handles[0]);
        builder.addUpload(uploadOf(builder, handles[0], new byte[] {2, 2, 2, 2}, 0L));
        UploadPassHelper helper = new UploadPassHelper(m_upload_pass_identifier,
                RenderingLimits.createDevelopmentDefaults());
        GraphPreparationTransaction firstTransaction = new GraphPreparationTransaction(
                m_execution_identity, definition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        helper.declareUploadWrites(
                firstTransaction.openPassEditor(m_upload_pass_identifier), builder);

        GraphPreparationTransaction secondTransaction = new GraphPreparationTransaction(
                m_execution_identity, definition(handles[0]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 2L, new GraphIdentityAllocator());
        assertThrows(RenderingOperationException.class, () -> helper.declareUploadWrites(
                secondTransaction.openPassEditor(m_upload_pass_identifier), builder));
        firstTransaction.close();
        secondTransaction.close();
    }
}
