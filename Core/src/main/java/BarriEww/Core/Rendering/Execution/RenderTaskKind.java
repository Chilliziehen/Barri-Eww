package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Category of one render task. Values are explicit protocol codes; the category never promises
 * that a backend capability is available.
 */
public enum RenderTaskKind {
    GRAPHICS(1),
    COMPUTE(2),
    COPY(3),
    RAY_TRACING(4),
    UPLOAD(5);

    private final int m_protocol_value;

    RenderTaskKind(int protocolValue) {
        m_protocol_value = protocolValue;
    }

    /**
     * @return int Explicit protocol value of this category
     */
    public int getProtocolValue() {
        return m_protocol_value;
    }

    /**
     * @param int protocolValue Wire value decoded from a request
     * @return RenderTaskKind Matching category
     * @throws IllegalArgumentException When the value is unknown
     */
    public static RenderTaskKind fromProtocolValue(int protocolValue) {
        for (RenderTaskKind taskKind : values()) {
            if (taskKind.m_protocol_value == protocolValue) {
                return taskKind;
            }
        }
        throw new IllegalArgumentException("Unknown render task kind: " + protocolValue);
    }
}
