package BarriEww.Core.Rendering.Interoperability;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One poll snapshot of a frame execution: the state the native runtime reports, the last receipt
 * sequence it produced and, when the execution completed with a readback request, the bytes it
 * copied. The state stays the raw native code because that numbering differs from the Java
 * coordinator's {@code ExecutionState}; the helpers below are the only places that interpret it.
 */
public final class FrameProgress {
    /** Native state of an accepted execution. */
    public static final int m_native_state_accepted = 1;
    /** Native state while the batches are recording. */
    public static final int m_native_state_recording = 2;
    /** Native state once every batch recorded. */
    public static final int m_native_state_ready = 3;
    /** Native state while batches are being submitted. */
    public static final int m_native_state_submitted = 4;
    /** Native state of a successfully completed execution. */
    public static final int m_native_state_completed = 5;
    /** Native state of an execution whose submission failed. */
    public static final int m_native_state_failed = 6;
    /** Native state of a cancelled execution. */
    public static final int m_native_state_cancelled = 7;
    /** Native state of an execution whose device was lost. */
    public static final int m_native_state_device_lost = 8;

    private final int m_native_state;
    private final long m_last_receipt_sequence;
    private final byte[] m_readback_bytes;

    /**
     * @param int nativeState Native execution state code
     * @param long lastReceiptSequence Highest receipt sequence the runtime produced
     * @param byte[] readbackBytes Owned readback bytes, or an empty array
     */
    public FrameProgress(int nativeState, long lastReceiptSequence, byte[] readbackBytes) {
        if (nativeState < m_native_state_accepted) {
            throw new IllegalArgumentException("nativeState is outside its domain: " + nativeState);
        }
        if (lastReceiptSequence < 0L) {
            throw new IllegalArgumentException(
                    "lastReceiptSequence must not be negative: " + lastReceiptSequence);
        }
        m_native_state = nativeState;
        m_last_receipt_sequence = lastReceiptSequence;
        m_readback_bytes = Objects.requireNonNull(readbackBytes, "readbackBytes").clone();
    }

    /**
     * @return int Raw native execution state code
     */
    public int getNativeState() {
        return m_native_state;
    }

    /**
     * @return long Highest receipt sequence the runtime produced
     */
    public long getLastReceiptSequence() {
        return m_last_receipt_sequence;
    }

    /**
     * @return byte[] Copy of the readback bytes, empty when there are none
     */
    public byte[] getReadbackBytes() {
        return m_readback_bytes.clone();
    }

    /**
     * @return boolean Whether the execution completed successfully
     */
    public boolean isCompleted() {
        return m_native_state == m_native_state_completed;
    }

    /**
     * @return boolean Whether the native runtime reported a terminal state
     */
    public boolean isTerminal() {
        return m_native_state == m_native_state_completed
            || m_native_state == m_native_state_failed
            || m_native_state == m_native_state_cancelled
            || m_native_state == m_native_state_device_lost;
    }
}
