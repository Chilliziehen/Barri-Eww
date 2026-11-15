package BarriEww.Core.Rendering.Foundation;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish through the completion queue.
 * Structured description of one failure, built only on the slow path. Native boundaries convert
 * their status into this object; Throwable never crosses the language boundary.
 */
public final class RenderingFailure {
    private final RenderingErrorCode m_error_code;
    private final ExecutionIdentity m_execution_identity;
    private final long m_pass_identifier;
    private final ResourceHandle m_resource_handle;
    private final String m_operation_name;
    private final String m_detail;
    private final Throwable m_cause;

    /**
     * @param RenderingErrorCode errorCode Failure category
     * @param ExecutionIdentity executionIdentity Execution that failed, or null before creation
     * @param long passIdentifier Pass that failed; zero means no specific pass
     * @param ResourceHandle resourceHandle Resource involved, or null
     * @param String operationName Non-blank name of the failed operation
     * @param String detail Additional bounded diagnostic text; may be empty
     * @param Throwable cause Java-only cause, or null
     * @throws IllegalArgumentException When passIdentifier is negative or the name is blank
     * @throws NullPointerException When errorCode or operationName is null
     */
    public RenderingFailure(RenderingErrorCode errorCode, ExecutionIdentity executionIdentity,
                            long passIdentifier, ResourceHandle resourceHandle,
                            String operationName, String detail, Throwable cause) {
        if (passIdentifier < 0L) {
            throw new IllegalArgumentException("passIdentifier must not be negative: "
                    + passIdentifier);
        }
        m_error_code = Objects.requireNonNull(errorCode, "errorCode");
        m_execution_identity = executionIdentity;
        m_pass_identifier = passIdentifier;
        m_resource_handle = resourceHandle;
        String checkedOperationName = Objects.requireNonNull(operationName, "operationName");
        if (checkedOperationName.isBlank()) {
            throw new IllegalArgumentException("operationName must not be blank");
        }
        m_operation_name = checkedOperationName;
        m_detail = detail == null ? "" : detail;
        m_cause = cause;
    }

    /**
     * @return RenderingErrorCode Failure category
     */
    public RenderingErrorCode getErrorCode() {
        return m_error_code;
    }

    /**
     * @return ExecutionIdentity Execution that failed, or null before creation
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Pass that failed; zero means no specific pass
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return ResourceHandle Resource involved, or null
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return String Non-blank failed-operation name
     */
    public String getOperationName() {
        return m_operation_name;
    }

    /**
     * @return String Bounded diagnostic detail; never null
     */
    public String getDetail() {
        return m_detail;
    }

    /**
     * @return Throwable Java-only cause, or null
     */
    public Throwable getCause() {
        return m_cause;
    }

    /**
     * @return String Bounded single-line diagnostic including the identity chain
     */
    public String formatDiagnostic() {
        StringBuilder diagnostic = new StringBuilder(160);
        diagnostic.append(m_error_code).append(" in ").append(m_operation_name);
        if (m_execution_identity != null) {
            diagnostic.append(" [").append(m_execution_identity).append(']');
        }
        if (m_pass_identifier != 0L) {
            diagnostic.append(" pass=").append(m_pass_identifier);
        }
        if (m_resource_handle != null) {
            diagnostic.append(" resource=").append(m_resource_handle);
        }
        if (!m_detail.isEmpty()) {
            diagnostic.append(": ");
            diagnostic.append(m_detail.length() > 240 ? m_detail.substring(0, 240) : m_detail);
        }
        return diagnostic.toString();
    }

    @Override
    public String toString() {
        return formatDiagnostic();
    }
}
