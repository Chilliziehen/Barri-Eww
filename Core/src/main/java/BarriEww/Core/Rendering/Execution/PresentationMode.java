package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Presentation vocabulary. Values are explicit protocol codes; ordinal order is never a value, and
 * the name never stands in for a measured device capability.
 */
public enum PresentationMode {
    CLEAR(1),
    HOST_COPY(2),
    WORLD_WITH_HOST_OVERLAY(3);

    private final int m_protocol_value;

    PresentationMode(int protocolValue) {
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
     * @return PresentationMode Matching constant
     * @throws IllegalArgumentException When the value is unknown
     */
    public static PresentationMode fromProtocolValue(int protocolValue) {
        for (PresentationMode candidate : values()) {
            if (candidate.m_protocol_value == protocolValue) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown PresentationMode protocol value: " + protocolValue);
    }
}
