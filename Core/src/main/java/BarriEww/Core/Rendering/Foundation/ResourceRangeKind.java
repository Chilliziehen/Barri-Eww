package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Which coordinate system a resource range is expressed in.
 */
public enum ResourceRangeKind {
    BUFFER_BYTE(1),
    IMAGE_SUBRESOURCE(2);

    private final int m_protocol_code;

    ResourceRangeKind(int protocolCode) {
        m_protocol_code = protocolCode;
    }

    /**
     * @return int Explicit protocol value of this range kind
     */
    public int getProtocolCode() {
        return m_protocol_code;
    }
}
