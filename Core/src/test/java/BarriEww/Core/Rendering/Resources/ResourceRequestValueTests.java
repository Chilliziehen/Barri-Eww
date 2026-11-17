package BarriEww.Core.Rendering.Resources;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for upload declarations, request entries and frame view wrappers. */
class ResourceRequestValueTests {

    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(111L, 0, 1L, ResourceKind.BUFFER);

    private static BufferResourceDescription createBufferDescription() {
        return new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 16L,
                CommandStreamBufferMemoryKind.DEVICE_LOCAL, Set.of(ResourceUsage.TRANSFER_DESTINATION));
    }

    @Test
    void uploadCopiesBytesAndValidatesPitches() {
        byte[] bytes = {1, 2, 3, 4};
        ResourceUpload upload = new ResourceUpload(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY, bytes,
                0L, 0L, 9L);
        bytes[0] = 9;
        byte[] returnedBytes = upload.getContentBytes();
        returnedBytes[1] = 9;

        assertArrayEquals(new byte[] {1, 2, 3, 4}, upload.getContentBytes());
        assertEquals(1L, upload.getUploadIdentifier());
        assertEquals(m_buffer_handle, upload.getTargetHandle());
        assertEquals(ResourceUploadKind.BUFFER_COPY, upload.getUploadKind());
        assertEquals(9L, upload.getDeclaredPassIdentifier());
        assertThrows(IllegalArgumentException.class, () -> new ResourceUpload(0L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                new byte[] {1}, 0L, 0L, 9L));
        assertThrows(IllegalArgumentException.class, () -> new ResourceUpload(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                new byte[0], 0L, 0L, 9L));
        assertThrows(IllegalArgumentException.class, () -> new ResourceUpload(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                new byte[] {1}, 4L, 0L, 9L));
        assertThrows(IllegalArgumentException.class, () -> new ResourceUpload(1L, m_buffer_handle,
                ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                new byte[] {1}, 0L, 0L, 0L));
    }

    @Test
    void requestEntryValidatesKindAndBorrowedRegistration() {
        ResourceRequestEntry entry = new ResourceRequestEntry(m_buffer_handle, 1L, 2L,
                createBufferDescription(), List.of(ResourceRange.createBufferRange(0L, 64L)),
                List.of(), 0L);

        assertEquals(m_buffer_handle, entry.getResourceHandle());
        assertEquals(1L, entry.getDescriptionRevision());
        assertEquals(2L, entry.getContentVersion());
        assertEquals(1, entry.getInitialContentRanges().size());
        assertTrue(entry.getProducerCompletions().isEmpty());
        assertEquals(0L, entry.getExternalRegistrationIdentifier());
        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestEntry(m_buffer_handle,
                0L, 1L, createBufferDescription(), List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestEntry(
                new ResourceHandle(111L, 0, 1L, ResourceKind.IMAGE), 1L, 1L,
                createBufferDescription(), List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestEntry(m_buffer_handle,
                1L, 1L, createBufferDescription(), List.of(), List.of(), 5L));
    }

    @Test
    void resolvedReferenceAndFrameViewKeepOpaqueIdentities() {
        ResolvedResourceReference reference = new ResolvedResourceReference(m_buffer_handle, 3L, 77L);
        assertEquals(m_buffer_handle, reference.getResourceHandle());
        assertEquals(3L, reference.getBackingGeneration());
        assertEquals(77L, reference.getNativeIdentifier());
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedResourceReference(m_buffer_handle, 0L, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedResourceReference(m_buffer_handle, 1L, 0L));

        FrameResourceView view = new FrameResourceView(
                new ExecutionIdentity(111L, 1L, 1L, 0L), 42L);
        assertEquals(42L, view.getTableIdentifier());
        assertFalse(view.isClosed());
        view.close();
        view.close();
        assertTrue(view.isClosed());
        assertThrows(IllegalArgumentException.class, () -> new FrameResourceView(
                new ExecutionIdentity(111L, 1L, 1L, 0L), 0L));
    }
}
