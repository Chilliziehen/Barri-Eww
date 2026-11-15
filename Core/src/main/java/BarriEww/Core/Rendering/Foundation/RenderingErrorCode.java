package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Stable category of a rendering failure. Codes are explicit protocol values and never derive
 * from declaration order; {@code CANCELLED} and {@code DEVICE_LOST} stay distinct.
 */
public enum RenderingErrorCode {
    INVALID_ARGUMENT(1, false),
    STALE_HANDLE(2, false),
    TYPE_MISMATCH(3, false),
    INVALID_RANGE(4, false),
    UNDECLARED_ACCESS(5, false),
    UNINITIALIZED_READ(6, false),
    DEPENDENCY_CYCLE(7, false),
    UNSUPPORTED_CAPABILITY(8, false),
    BUDGET_EXCEEDED(9, true),
    ALLOCATION_FAILED(10, true),
    PIPELINE_FAILED(11, true),
    RECORDING_FAILED(12, false),
    SUBMISSION_FAILED(13, false),
    PRESENTATION_FAILED(14, false),
    DEVICE_LOST(15, false),
    CANCELLED(16, false),
    INTERNAL_FAILURE(17, false),
    NOT_READY(18, false);

    private final int m_protocol_code;
    private final boolean m_is_retryable_before_submission;

    RenderingErrorCode(int protocolCode, boolean isRetryableBeforeSubmission) {
        m_protocol_code = protocolCode;
        m_is_retryable_before_submission = isRetryableBeforeSubmission;
    }

    /**
     * @return int Explicit protocol value of this error category
     */
    public int getProtocolCode() {
        return m_protocol_code;
    }

    /**
     * @return boolean Whether a declared fallback may retry this failure before submission
     */
    public boolean isRetryableBeforeSubmission() {
        return m_is_retryable_before_submission;
    }

    /**
     * @param int protocolCode Wire value decoded from a native status
     * @return RenderingErrorCode Matching category
     * @throws IllegalArgumentException When the protocol code is unknown to this build
     */
    public static RenderingErrorCode fromProtocolCode(int protocolCode) {
        for (RenderingErrorCode errorCode : values()) {
            if (errorCode.m_protocol_code == protocolCode) {
                return errorCode;
            }
        }
        throw new IllegalArgumentException("Unknown rendering error protocol code: " + protocolCode);
    }
}
