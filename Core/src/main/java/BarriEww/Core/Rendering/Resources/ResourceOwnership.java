package BarriEww.Core.Rendering.Resources;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical retention policy of a resource; it never permits releasing physical memory on its own.
 */
public enum ResourceOwnership {
    TRANSIENT(1),
    ASSET(2),
    PERSISTENT(3),
    BORROWED(4);

    private final int m_protocol_code;

    ResourceOwnership(int protocolCode) {
        m_protocol_code = protocolCode;
    }

    /**
     * @return int Explicit protocol value of this ownership
     */
    public int getProtocolCode() {
        return m_protocol_code;
    }
}
