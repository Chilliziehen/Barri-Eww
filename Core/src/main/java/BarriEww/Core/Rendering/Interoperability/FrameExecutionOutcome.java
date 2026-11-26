package BarriEww.Core.Rendering.Interoperability;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Result of one completed frame execution: the published frame table, the consumed ticket, the last
 * receipt sequence and the optional readback bytes the runtime copied into the response.
 */
public final class FrameExecutionOutcome {
    private final long m_frame_table_token;
    private final long m_ticket_token;
    private final long m_last_receipt_sequence;
    private final byte[] m_readback_bytes;

    /**
     * @param long frameTableToken Published frame table token
     * @param long ticketToken Consumed execution ticket token
     * @param long lastReceiptSequence Highest receipt sequence the runtime produced
     * @param byte[] readbackBytes Owned readback bytes, or an empty array
     */
    public FrameExecutionOutcome(long frameTableToken, long ticketToken,
                                 long lastReceiptSequence, byte[] readbackBytes) {
        if (frameTableToken <= 0L || ticketToken <= 0L || lastReceiptSequence < 0L) {
            throw new IllegalArgumentException(
                    "frame table, ticket and receipt sequence are outside their domain");
        }
        m_frame_table_token = frameTableToken;
        m_ticket_token = ticketToken;
        m_last_receipt_sequence = lastReceiptSequence;
        m_readback_bytes = Objects.requireNonNull(readbackBytes, "readbackBytes").clone();
    }

    /**
     * @return long Published frame table token
     */
    public long getFrameTableToken() {
        return m_frame_table_token;
    }

    /**
     * @return long Consumed execution ticket token
     */
    public long getTicketToken() {
        return m_ticket_token;
    }

    /**
     * @return long Highest receipt sequence the runtime produced
     */
    public long getLastReceiptSequence() {
        return m_last_receipt_sequence;
    }

    /**
     * @return byte[] Copy of the readback bytes, empty when the frame requested none
     */
    public byte[] getReadbackBytes() {
        return m_readback_bytes.clone();
    }
}
