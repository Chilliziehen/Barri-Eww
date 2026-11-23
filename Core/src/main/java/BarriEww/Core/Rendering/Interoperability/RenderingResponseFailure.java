package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Structured failure of one operation as reported by the FailureContext64 response record. The
 * operation name and detail text live in the DETAIL_TEXT section.
 */
public final class RenderingResponseFailure {
    private final int m_error_code;
    private final int m_phase;
    private final long m_pass_identifier;
    private final long m_command_index;
    private final int m_native_result;
    private final ResourceHandle m_resource_handle;

    RenderingResponseFailure(int errorCode, int phase, long passIdentifier, long commandIndex,
                             int nativeResult, ResourceHandle resourceHandle) {
        m_error_code = errorCode;
        m_phase = phase;
        m_pass_identifier = passIdentifier;
        m_command_index = commandIndex;
        m_native_result = nativeResult;
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
    }

    public int getErrorCode() {
        return m_error_code;
    }

    public int getPhase() {
        return m_phase;
    }

    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    public long getCommandIndex() {
        return m_command_index;
    }

    public int getNativeResult() {
        return m_native_result;
    }

    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }
}
