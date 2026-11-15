package BarriEww.Core.Rendering.Foundation;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable failure carrier; safe to hand to the coordinator.
 * Checked exception used by the Java control layer for structured rendering failures.
 */
public final class RenderingOperationException extends Exception {
    private static final long m_serial_version_identifier = 1L;

    private final RenderingFailure m_failure;

    /**
     * @param RenderingFailure failure Structured failure this exception reports
     * @throws NullPointerException When failure is null
     */
    public RenderingOperationException(RenderingFailure failure) {
        super(Objects.requireNonNull(failure, "failure").formatDiagnostic(), failure.getCause());
        m_failure = failure;
    }

    /**
     * @return RenderingFailure Structured failure this exception reports
     */
    public RenderingFailure getFailure() {
        return m_failure;
    }
}
