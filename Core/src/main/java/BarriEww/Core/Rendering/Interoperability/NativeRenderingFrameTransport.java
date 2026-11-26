package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance serves one runtime on the thread that owns it.
 * Production frame transport over the 0.2 FFM binding. It opens its own library handle, forwards
 * realize/enqueue/submit/poll and decodes every response itself, so a status that is not success is
 * reported as a checked failure carrying the boundary's own detail instead of a completed frame.
 * @warning MemoryOwnership: The binding owns the library handle; the runtime token stays owned by the
 * runtime this transport was created for.
 */
public final class NativeRenderingFrameTransport implements RenderingFrameTransport, AutoCloseable {
    private static final long m_request_byte_capacity = 262144L;
    private static final long m_response_byte_capacity = 65536L;

    private final Path m_native_library_path;
    private final long m_runtime_token;
    private NativeRenderingProtocolBinding m_binding;

    /**
     * @param Path nativeLibraryPath Absolute path of the FFM library
     * @param long runtimeToken Runtime this transport drives
     * @throws IllegalArgumentException When the library path is relative or the token is not positive
     */
    public NativeRenderingFrameTransport(Path nativeLibraryPath, long runtimeToken) {
        Objects.requireNonNull(nativeLibraryPath, "nativeLibraryPath");
        if (!nativeLibraryPath.isAbsolute()) {
            throw new IllegalArgumentException(
                    "native library path must be absolute: " + nativeLibraryPath);
        }
        if (runtimeToken <= 0L) {
            throw new IllegalArgumentException("runtimeToken must be positive: " + runtimeToken);
        }
        m_native_library_path = nativeLibraryPath;
        m_runtime_token = runtimeToken;
    }

    @Override
    public long realizeFrame(long runtimeToken, byte[] request)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("realizeFrame");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment requestSegment = toSegment(arena, request);
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.realizeRenderingFrame(m_runtime_token, requestSegment,
                        response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("realizeFrame", "the realize call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "realizeFrame");
            return requireSubjectToken(response, "realizeFrame");
        }
    }

    @Override
    public long enqueueFrame(long runtimeToken, byte[] request)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("enqueueFrame");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment requestSegment = toSegment(arena, request);
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.enqueueRenderingFrame(m_runtime_token, requestSegment,
                        response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("enqueueFrame", "the enqueue call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "enqueueFrame");
            return requireSubjectToken(response, "enqueueFrame");
        }
    }

    @Override
    public void submitReady(long runtimeToken, long ticketToken)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("submitReady");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.submitReadyRenderingExecution(m_runtime_token,
                        ticketToken, 0L, response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("submitReady", "the submit call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "submitReady");
        }
    }

    @Override
    public FrameProgress pollExecution(long runtimeToken, long ticketToken,
                                       long afterReceiptSequence)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("pollExecution");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.pollRenderingExecution(m_runtime_token, ticketToken,
                        afterReceiptSequence, response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("pollExecution", "the poll call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "pollExecution");
            final RenderingResponseView responseView = decode(response, "pollExecution");
            return new FrameProgress(responseView.getExecutionState(),
                    responseView.getLastReceiptSequence(), readReadbackBytes(responseView));
        }
    }

    @Override
    public void releaseExecution(long runtimeToken, long ticketToken)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("releaseExecution");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.releaseRenderingExecution(runtimeToken, ticketToken,
                        response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("releaseExecution", "the release call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "releaseExecution");
        }
    }

    @Override
    public void releaseFrameResources(long runtimeToken, long frameTableToken)
            throws RenderingOperationException {
        final NativeRenderingProtocolBinding binding = requireBinding("releaseFrameResources");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = binding.releaseRenderingFrameResources(runtimeToken,
                        frameTableToken, response);
            } catch (NativeRenderingProtocolBinding.RenderingInvocationException invocationFailure) {
                throw failure("releaseFrameResources", "the release call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "releaseFrameResources");
        }
    }

    @Override
    public void close() {
        if (m_binding != null) {
            m_binding.close();
            m_binding = null;
        }
    }

    /**
     * @return long Runtime token this transport drives
     */
    public long getRuntimeToken() {
        return m_runtime_token;
    }

    private NativeRenderingProtocolBinding requireBinding(String operationName)
            throws RenderingOperationException {
        if (m_binding != null) {
            return m_binding;
        }
        try {
            m_binding = NativeRenderingProtocolBinding.open(m_native_library_path);
        } catch (IOException openFailure) {
            throw failure(operationName, "the native library could not be opened", openFailure);
        }
        return m_binding;
    }

    private static MemorySegment toSegment(Arena arena, byte[] requestBytes)
            throws RenderingOperationException {
        if (requestBytes == null || requestBytes.length == 0
            || requestBytes.length > m_request_byte_capacity) {
            throw failure("request", "the request bytes are outside the transport budget", null);
        }
        MemorySegment request = arena.allocate(requestBytes.length, 8L);
        MemorySegment.copy(requestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                requestBytes.length);
        return request;
    }

    private static void requireSuccess(MemorySegment response, int operationStatus,
                                       String operationName) throws RenderingOperationException {
        final RenderingResponseView responseView = decode(response, operationName);
        if (!responseView.isSuccess()) {
            String detail = operationName;
            try {
                detail = RenderingResponseReader.readDetailText(responseView);
            } catch (RuntimeException ignoredDetailFailure) {
                /* The status alone still identifies the failure. */
            }
            throw failure(operationName, "boundary reported: " + detail, null);
        }
    }

    private static long requireSubjectToken(MemorySegment response, String operationName)
            throws RenderingOperationException {
        long subjectToken = decode(response, operationName).getSubjectToken();
        if (subjectToken <= 0L) {
            throw failure(operationName, "the response carries no subject token", null);
        }
        return subjectToken;
    }

    private static RenderingResponseView decode(MemorySegment response, String operationName)
            throws RenderingOperationException {
        try {
            return RenderingResponseReader.decode(response);
        } catch (RuntimeException decodeFailure) {
            throw failure(operationName, "the response could not be decoded", decodeFailure);
        }
    }

    private static byte[] readReadbackBytes(RenderingResponseView responseView) {
        final var dataSection = responseView.findSection(
                RenderingResponseView.m_section_data_bytes);
        if (dataSection.isEmpty() || dataSection.get().getByteSize() == 0L) {
            return new byte[0];
        }
        MemorySegment payload = responseView.payloadOf(dataSection.get());
        byte[] readbackBytes = new byte[(int) dataSection.get().getByteSize()];
        for (int byteIndex = 0; byteIndex < readbackBytes.length; byteIndex++) {
            readbackBytes[byteIndex] = payload.get(ValueLayout.JAVA_BYTE, byteIndex);
        }
        return readbackBytes;
    }

    private static RenderingOperationException failure(String operationName, String detail,
                                                       Throwable cause) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INTERNAL_FAILURE, null, 0L, null, operationName, detail, cause));
    }
}
