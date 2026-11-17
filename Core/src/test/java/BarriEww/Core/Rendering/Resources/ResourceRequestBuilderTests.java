package BarriEww.Core.Rendering.Resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for request collection, upload issuing and budget rules. */
class ResourceRequestBuilderTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(131L, 1L, 1L, 0L);
    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(131L, 0, 1L, ResourceKind.BUFFER);

    private static ResourceRequestEntry createEntry() {
        return new ResourceRequestEntry(m_buffer_handle, 1L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 16L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(ResourceRange.createBufferRange(0L, 64L)), List.of(), 0L);
    }

    private static ResourceUpload createUpload(ResourceRequestBuilder builder)
            throws RenderingOperationException {
        return new ResourceUpload(builder.allocateUploadIdentifier(), m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                new byte[] {1, 2, 3, 4}, 0L, 0L, 9L);
    }

    private static ResourceRequestBuilder createBuilder(RenderingLimits limits) {
        return new ResourceRequestBuilder(m_execution_identity, limits);
    }

    @Test
    void builderCollectsEntriesUploadsAndPublishesOneBatch() throws Exception {
        ResourceRequestBuilder builder = createBuilder(RenderingLimits.createDevelopmentDefaults());
        ResourceRequestEntry entry = createEntry();
        builder.addResource(entry);
        ResourceUpload upload = createUpload(builder);
        builder.addUpload(upload);
        assertEquals(4L, builder.getTotalUploadByteCount());
        assertTrue(builder.getIssuedUploadIdentifiers().contains(upload.getUploadIdentifier()));

        ResourceRequestBatch batch = builder.finish();
        assertEquals(1, batch.getEntries().size());
        assertEquals(1, batch.getUploads().size());
        assertTrue(batch.containsEntry(m_buffer_handle));
        assertTrue(builder.isFinished());
        assertThrows(RenderingOperationException.class,
                () -> builder.addResource(entry));
        builder.close();
    }

    @Test
    void duplicateEntriesUploadsAndIdentityRulesAreEnforced() throws Exception {
        ResourceRequestBuilder builder = createBuilder(RenderingLimits.createDevelopmentDefaults());
        builder.addResource(createEntry());
        builder.addResource(createEntry());

        RenderingOperationException unissuedUpload = assertThrows(
                RenderingOperationException.class,
                () -> builder.addUpload(new ResourceUpload(999L, m_buffer_handle,
                        ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                        new byte[] {1}, 0L, 0L, 9L)));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                unissuedUpload.getFailure().getErrorCode());

        ResourceUpload upload = createUpload(builder);
        builder.addUpload(upload);
        assertThrows(RenderingOperationException.class, () -> builder.addUpload(upload));

        builder.sealUploadPass(9L);
        long sealedUploadIdentifier = builder.allocateUploadIdentifier();
        RenderingOperationException sealedFailure = assertThrows(
                RenderingOperationException.class,
                () -> builder.addUpload(new ResourceUpload(sealedUploadIdentifier, m_buffer_handle,
                        ResourceRange.createBufferRange(4L, 4L), ResourceUploadKind.BUFFER_COPY,
                        new byte[] {2}, 0L, 0L, 9L)));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                sealedFailure.getFailure().getErrorCode());
        builder.close();
    }

    @Test
    void unknownTargetsAndBudgetsAreRejected() throws Exception {
        ResourceRequestBuilder builder = createBuilder(RenderingLimits.createDevelopmentDefaults());
        long uploadIdentifier = builder.allocateUploadIdentifier();
        RenderingOperationException unknownTarget = assertThrows(
                RenderingOperationException.class,
                () -> builder.addUpload(new ResourceUpload(uploadIdentifier, m_buffer_handle,
                        ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                        new byte[] {1}, 0L, 0L, 9L)));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                unknownTarget.getFailure().getErrorCode());

        RenderingLimits tinyBudget = new RenderingLimits(8, 8, 8, 8, 8, 2L, 1024L, 1, 1, 1, 1,
                1024L);
        ResourceRequestBuilder tinyBuilder = createBuilder(tinyBudget);
        tinyBuilder.addResource(createEntry());
        long secondUploadIdentifier = tinyBuilder.allocateUploadIdentifier();
        RenderingOperationException byteBudget = assertThrows(RenderingOperationException.class,
                () -> tinyBuilder.addUpload(new ResourceUpload(secondUploadIdentifier,
                        m_buffer_handle, ResourceRange.createBufferRange(0L, 4L),
                        ResourceUploadKind.BUFFER_COPY, new byte[] {1, 2, 3, 4}, 0L, 0L, 9L)));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED, byteBudget.getFailure().getErrorCode());
        builder.close();
        tinyBuilder.close();
    }

    @Test
    void conflictAndClosedStatesAreRejected() throws Exception {
        ResourceRequestBuilder builder = createBuilder(RenderingLimits.createDevelopmentDefaults());
        builder.addResource(createEntry());
        ResourceRequestEntry conflictingEntry = new ResourceRequestEntry(m_buffer_handle, 2L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 16L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(ResourceRange.createBufferRange(0L, 64L)), List.of(), 0L);
        RenderingOperationException conflict = assertThrows(RenderingOperationException.class,
                () -> builder.addResource(conflictingEntry));
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT, conflict.getFailure().getErrorCode());

        builder.close();
        builder.close();
        RenderingOperationException closedFailure = assertThrows(
                RenderingOperationException.class, builder::finish);
        assertEquals(RenderingErrorCode.INVALID_ARGUMENT,
                closedFailure.getFailure().getErrorCode());
        assertThrows(RenderingOperationException.class, builder::allocateUploadIdentifier);
    }
}
