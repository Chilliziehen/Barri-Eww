package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for residency bookkeeping and per-execution upload ledgers. */
class AssetResidencyTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(221L, 1L, 1L, 0L);
    private static final ExecutionIdentity m_other_execution_identity =
            new ExecutionIdentity(221L, 1L, 2L, 0L);
    private static final ResourceHandle m_texture_handle =
            new ResourceHandle(221L, 0, 1L, ResourceKind.IMAGE);

    private static AssetResidencyRecord createRecord() {
        return new AssetResidencyRecord(m_texture_handle, 3L,
                List.of(ResourceRange.createBufferRange(0L, 64L)));
    }

    @Test
    void residencyAdvancesOnlyWithRealSubmissions() {
        AssetResidencyRecord record = createRecord();
        assertEquals(AssetResidencyState.UNSCHEDULED, record.getState());
        assertNull(record.getUploadExecution());

        record.markPrepared(m_execution_identity);
        assertEquals(AssetResidencyState.PREPARED, record.getState());
        assertEquals(m_execution_identity, record.getUploadExecution());
        assertFalse(record.isFullySubmitted());
        assertThrows(IllegalStateException.class,
                () -> record.markCompleted(List.of()));

        CompletionToken token = new CompletionToken(1L, 0, 4L);
        record.acceptSubmittedRanges(List.of(ResourceRange.createBufferRange(0L, 32L)), token);
        assertEquals(AssetResidencyState.PREPARED, record.getState());
        record.acceptSubmittedRanges(List.of(ResourceRange.createBufferRange(32L, 32L)), token);
        assertEquals(AssetResidencyState.SUBMITTED, record.getState());
        assertTrue(record.isFullySubmitted());
        assertEquals(1, record.getRequiredRanges().size());
        assertEquals(2, record.getSubmittedRanges().size());
        assertEquals(List.of(token), record.getProducerCompletions());

        assertThrows(IllegalArgumentException.class,
                () -> record.markCompleted(List.of(new CompletionToken(1L, 0, 5L))));
        record.markCompleted(List.of(token));
        assertEquals(AssetResidencyState.COMPLETED, record.getState());
        assertThrows(IllegalStateException.class,
                () -> record.markPrepared(m_execution_identity));
    }

    @Test
    void failureAndCancellationKeepAcceptedFacts() {
        AssetResidencyRecord record = createRecord();
        record.markPrepared(m_execution_identity);
        CompletionToken token = new CompletionToken(1L, 0, 6L);
        record.acceptSubmittedRanges(List.of(ResourceRange.createBufferRange(0L, 32L)), token);
        record.cancelUnsubmittedExecution(m_other_execution_identity);
        assertEquals(AssetResidencyState.PREPARED, record.getState());
        record.cancelUnsubmittedExecution(m_execution_identity);
        assertEquals(AssetResidencyState.PREPARED, record.getState());
        assertEquals(1, record.getSubmittedRanges().size());

        record.markFailed(new RenderingFailure(RenderingErrorCode.ALLOCATION_FAILED,
                m_execution_identity, 0L, m_texture_handle, "reside", "", null));
        assertEquals(AssetResidencyState.FAILED, record.getState());
        assertEquals(RenderingErrorCode.ALLOCATION_FAILED, record.getFailure().getErrorCode());

        AssetResidencyRecord unsubmittedRecord = createRecord();
        unsubmittedRecord.markPrepared(m_execution_identity);
        unsubmittedRecord.cancelUnsubmittedExecution(m_execution_identity);
        assertEquals(AssetResidencyState.UNSCHEDULED, unsubmittedRecord.getState());
        assertNull(unsubmittedRecord.getUploadExecution());
    }

    @Test
    void uploadLedgerRequiresVersionsAndRangesPerHandle() {
        AssetUploadLedger ledger = new AssetUploadLedger(m_execution_identity,
                Map.of(m_texture_handle, 3L),
                Map.of(m_texture_handle, List.of(ResourceRange.createBufferRange(0L, 64L))));

        assertEquals(m_execution_identity, ledger.getExecutionIdentity());
        assertEquals(3L, ledger.requireContentVersion(m_texture_handle));
        assertEquals(1, ledger.getRequiredRanges().get(m_texture_handle).size());
        assertThrows(IllegalArgumentException.class,
                () -> ledger.requireContentVersion(new ResourceHandle(221L, 1, 1L,
                        ResourceKind.IMAGE)));
        assertThrows(IllegalArgumentException.class, () -> new AssetUploadLedger(
                m_execution_identity, Map.of(m_texture_handle, 0L),
                Map.of(m_texture_handle, List.of())));
        assertThrows(IllegalArgumentException.class, () -> new AssetUploadLedger(
                m_execution_identity, Map.of(m_texture_handle, 1L), Map.of()));
    }
}
