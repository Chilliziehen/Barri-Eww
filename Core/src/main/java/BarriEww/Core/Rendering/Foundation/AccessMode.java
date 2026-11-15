package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * How one declared access touches a resource partition. Values are explicit protocol codes.
 */
public enum AccessMode {
    READ(1),
    WRITE(2),
    READ_WRITE(3);

    private final int m_protocol_code;

    AccessMode(int protocolCode) {
        m_protocol_code = protocolCode;
    }

    /**
     * @return int Explicit protocol value of this access mode
     */
    public int getProtocolCode() {
        return m_protocol_code;
    }

    /**
     * @return boolean Whether this access reads previous or produced content
     */
    public boolean includesRead() {
        return this == READ || this == READ_WRITE;
    }

    /**
     * @return boolean Whether this access writes content
     */
    public boolean includesWrite() {
        return this == WRITE || this == READ_WRITE;
    }

    /**
     * @param int protocolCode Wire value decoded from a request
     * @return AccessMode Matching access mode
     * @throws IllegalArgumentException When the protocol code is unknown
     */
    public static AccessMode fromProtocolCode(int protocolCode) {
        return switch (protocolCode) {
            case 1 -> READ;
            case 2 -> WRITE;
            case 3 -> READ_WRITE;
            default -> throw new IllegalArgumentException(
                    "Unknown access mode protocol code: " + protocolCode);
        };
    }
}
