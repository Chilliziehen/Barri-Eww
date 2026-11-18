package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Presentation vocabulary. Values are explicit protocol codes; ordinal order is never a value, and
 * the name never stands in for a measured device capability.
 */
public enum PresentationColorEncoding {
    UNKNOWN(0),
    LINEAR(1),
    SRGB_ENCODED(2);

    private final int m_protocol_value;

    PresentationColorEncoding(int protocolValue) {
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
     * @return PresentationColorEncoding Matching constant
     * @throws IllegalArgumentException When the value is unknown
     */
    public static PresentationColorEncoding fromProtocolValue(int protocolValue) {
        for (PresentationColorEncoding candidate : values()) {
            if (candidate.m_protocol_value == protocolValue) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown PresentationColorEncoding protocol value: " + protocolValue);
    }
}
