package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Presentation vocabulary. Values are explicit protocol codes; ordinal order is never a value, and
 * the name never stands in for a measured device capability.
 */
public enum PresentationOutcomeState {
    NONE(0),
    ACQUIRED(1),
    PRESENTED(2),
    SUBOPTIMAL(3),
    RECREATE_REQUIRED(4),
    SURFACE_UNAVAILABLE(5),
    FAILED(6),
    DEVICE_LOST(7);

    private final int m_protocol_value;

    PresentationOutcomeState(int protocolValue) {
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
     * @return PresentationOutcomeState Matching constant
     * @throws IllegalArgumentException When the value is unknown
     */
    public static PresentationOutcomeState fromProtocolValue(int protocolValue) {
        for (PresentationOutcomeState candidate : values()) {
            if (candidate.m_protocol_value == protocolValue) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown PresentationOutcomeState protocol value: " + protocolValue);
    }
}
