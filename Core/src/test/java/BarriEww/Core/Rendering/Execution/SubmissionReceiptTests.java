package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for submitted use records and receipts. */
class SubmissionReceiptTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(161L, 1L, 1L, 0L);
    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(161L, 0, 1L, ResourceKind.BUFFER);

    private static SubmissionResourceUse createUse() {
        return new SubmissionResourceUse(m_buffer_handle,
                ResourceRange.createBufferRange(0L, 16L), AccessMode.WRITE, 5L, 2L);
    }

    @Test
    void resourceUseKeepsLogicalAndBackingIdentities() {
        SubmissionResourceUse use = createUse();
        assertEquals(m_buffer_handle, use.getResourceHandle());
        assertEquals(ResourceRange.createBufferRange(0L, 16L), use.getResourceRange());
        assertEquals(AccessMode.WRITE, use.getAccessMode());
        assertEquals(5L, use.getBackingIdentifier());
        assertEquals(2L, use.getBackingGeneration());
        assertThrows(IllegalArgumentException.class, () -> new SubmissionResourceUse(
                m_buffer_handle, ResourceRange.createBufferRange(0L, 16L), AccessMode.WRITE, 0L,
                1L));
        assertThrows(IllegalArgumentException.class, () -> new SubmissionResourceUse(
                m_buffer_handle, ResourceRange.createBufferRange(0L, 16L), AccessMode.WRITE, 1L,
                0L));
    }

    @Test
    void receiptRequiresPositiveSequencesAndRealToken() {
        CompletionToken completionToken = new CompletionToken(1L, 0, 7L);
        SubmissionReceipt receipt = new SubmissionReceipt(m_execution_identity, 3L, 2L,
                completionToken, List.of(createUse()));

        assertEquals(m_execution_identity, receipt.getExecutionIdentity());
        assertEquals(3L, receipt.getReceiptSequence());
        assertEquals(2L, receipt.getSubmissionBatchIdentifier());
        assertEquals(completionToken, receipt.getCompletionToken());
        assertEquals(1, receipt.getResourceUses().size());
        assertThrows(IllegalArgumentException.class, () -> new SubmissionReceipt(
                m_execution_identity, 0L, 2L, completionToken, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SubmissionReceipt(
                m_execution_identity, 3L, 0L, completionToken, List.of()));
        assertThrows(NullPointerException.class, () -> new SubmissionReceipt(
                m_execution_identity, 3L, 2L, null, List.of()));
    }
}
