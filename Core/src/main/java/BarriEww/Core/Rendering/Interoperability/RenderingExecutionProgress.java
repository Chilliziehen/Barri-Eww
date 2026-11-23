package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Progress of one execution as reported by the ExecutionProgress64 response record.
 */
public final class RenderingExecutionProgress {
    private final int m_state;
    private final int m_recorded_task_count;
    private final int m_terminal_task_count;
    private final int m_total_task_count;
    private final long m_first_available_receipt_sequence;
    private final long m_last_available_receipt_sequence;
    private final int m_returned_receipt_count;
    private final int m_required_response_byte_count;
    private final long m_flags;

    RenderingExecutionProgress(int state, int recordedTaskCount, int terminalTaskCount,
                               int totalTaskCount, long firstAvailableReceiptSequence,
                               long lastAvailableReceiptSequence, int returnedReceiptCount,
                               int requiredResponseByteCount, long flags) {
        m_state = state;
        m_recorded_task_count = recordedTaskCount;
        m_terminal_task_count = terminalTaskCount;
        m_total_task_count = totalTaskCount;
        m_first_available_receipt_sequence = firstAvailableReceiptSequence;
        m_last_available_receipt_sequence = lastAvailableReceiptSequence;
        m_returned_receipt_count = returnedReceiptCount;
        m_required_response_byte_count = requiredResponseByteCount;
        m_flags = flags;
    }

    public int getState() {
        return m_state;
    }

    public int getRecordedTaskCount() {
        return m_recorded_task_count;
    }

    public int getTerminalTaskCount() {
        return m_terminal_task_count;
    }

    public int getTotalTaskCount() {
        return m_total_task_count;
    }

    public long getFirstAvailableReceiptSequence() {
        return m_first_available_receipt_sequence;
    }

    public long getLastAvailableReceiptSequence() {
        return m_last_available_receipt_sequence;
    }

    public int getReturnedReceiptCount() {
        return m_returned_receipt_count;
    }

    public int getRequiredResponseByteCount() {
        return m_required_response_byte_count;
    }

    public long getFlags() {
        return m_flags;
    }
}
