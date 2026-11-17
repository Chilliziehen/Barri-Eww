package BarriEww.Core.Rendering.Execution;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Native-visible execution state. Values are explicit protocol codes and never ordinal order.
 */
public enum ExecutionState {
    ACCEPTED(1),
    WAITING_FOR_RECORDING_DEPENDENCIES(2),
    RECORDING(3),
    RECORDED(4),
    WAITING_FOR_SUBMISSION_DEPENDENCIES(5),
    PARTIALLY_SUBMITTED(6),
    SUBMITTED(7),
    COMPLETED(8),
    CANCELLED_BEFORE_SUBMIT(9),
    FAILED_BEFORE_SUBMIT(10),
    FAILED_AFTER_SUBMIT(11),
    DEVICE_LOST(12),
    RETIRED(13);

    private final int m_protocol_value;

    ExecutionState(int protocolValue) {
        m_protocol_value = protocolValue;
    }

    /**
     * @return int Explicit protocol value of this state
     */
    public int getProtocolValue() {
        return m_protocol_value;
    }

    /**
     * @param int protocolValue Wire value decoded from a native status
     * @return ExecutionState Matching state
     * @throws IllegalArgumentException When the value is unknown
     */
    public static ExecutionState fromProtocolValue(int protocolValue) {
        for (ExecutionState executionState : values()) {
            if (executionState.m_protocol_value == protocolValue) {
                return executionState;
            }
        }
        throw new IllegalArgumentException("Unknown execution state: " + protocolValue);
    }
}
