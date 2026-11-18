package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Presentation vocabulary. Values are explicit protocol codes; ordinal order is never a value, and
 * the name never stands in for a measured device capability.
 */
public enum PresentationAlphaMode {
    UNKNOWN(0),
    OPAQUE(1),
    STRAIGHT(2),
    PREMULTIPLIED(3);

    private final int m_protocol_value;

    PresentationAlphaMode(int protocolValue) {
        m_protocol_value = protocolValue;
    }

    /**
     * @return int Explicit protocol value of this constant
     */
    public int getProtocolValue() {
        return m_protocol_value;
    }

    /**
     * @param int protocolValue Wire value decoded from a request or native status
     * @return PresentationAlphaMode Matching constant
     * @throws IllegalArgumentException When the value is unknown
     */
    public static PresentationAlphaMode fromProtocolValue(int protocolValue) {
        for (PresentationAlphaMode candidate : values()) {
            if (candidate.m_protocol_value == protocolValue) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown PresentationAlphaMode protocol value: " + protocolValue);
    }
}
