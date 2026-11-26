package BarriEww.Mod;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding;
import BarriEww.Core.Rendering.Interoperability.RenderingResponseReader;
import BarriEww.Core.Rendering.Interoperability.RenderingResponseView;
import BarriEww.Core.Rendering.Interoperability.RenderingRuntimeRequestWriter;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.Objects;

/**
 * @note ThreadSafety: Render-thread-confined through {@link RenderingRuntimeHost}.
 * Production transport over the 0.2 FFM binding: it opens the extracted library once, encodes the
 * create request from the borrowed Minecraft handles and forwards every call to the boundary. All
 * budgets and generations come from the approved Phase 1 defaults.
 * @warning MemoryOwnership: The binding owns the library handle; Minecraft owns every Vulkan object
 * behind the borrowed handles and this transport never destroys one.
 */
public final class NativeRenderingRuntimeTransport implements RenderingRuntimeTransport {
    private static final long m_response_byte_capacity = 65536L;

    private final Path m_native_library_path;
    private final PresentationBootstrapHandles m_bootstrap_handles;
    private final RenderingLimits m_limits;
    private final long m_device_generation;
    private final long m_host_owner_generation;
    private final long m_drain_timeout_nanoseconds;
    /** Capabilities the attach response reported; null until a device is attached. */
    private BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
            m_device_capabilities;
    private NativeRenderingProtocolBinding m_binding;

    /**
     * @param Path nativeLibraryPath Absolute path of the extracted FFM library
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed Minecraft handles
     * @param RenderingLimits limits Budgets of the runtime
     * @param long deviceGeneration Generation stamped on submissions
     * @param long drainTimeoutNanoseconds Bounded drain budget
     */
    public NativeRenderingRuntimeTransport(Path nativeLibraryPath,
                                           PresentationBootstrapHandles bootstrapHandles,
                                           RenderingLimits limits, long deviceGeneration,
                                           long drainTimeoutNanoseconds) {
        m_native_library_path = Objects.requireNonNull(nativeLibraryPath, "nativeLibraryPath");
        m_bootstrap_handles = Objects.requireNonNull(bootstrapHandles, "bootstrapHandles");
        m_limits = Objects.requireNonNull(limits, "limits");
        m_device_generation = deviceGeneration;
        m_host_owner_generation = RenderingRuntimeRequestWriter.m_first_host_owner_generation;
        m_drain_timeout_nanoseconds = drainTimeoutNanoseconds;
    }

    @Override
    public long createRuntime() throws RenderingOperationException {
        if (m_binding == null) {
            try {
                m_binding = NativeRenderingProtocolBinding.open(m_native_library_path);
            } catch (IOException openFailure) {
                throw failure("createRuntime", "the native library could not be opened",
                        openFailure);
            }
        }
        final byte[] createRequestBytes;
        try {
            createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(
                    m_bootstrap_handles, m_limits, m_device_generation, m_host_owner_generation,
                    RenderingRuntimeRequestWriter.m_default_capability_mask);
        } catch (IllegalArgumentException invalidRequest) {
            throw failure("createRuntime", "the create request is invalid", invalidRequest);
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = m_binding.createRenderingRuntime(request, response);
            } catch (BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding
                    .RenderingInvocationException invocationFailure) {
                throw failure("createRuntime", "the create call failed", invocationFailure);
            }
            return requireSuccess(response, operationStatus, "createRuntime", 0L);
        }
    }

    @Override
    public void attachDevice(long runtimeToken) throws RenderingOperationException {
        if (m_binding == null) {
            throw failure("attachDevice", "the native library is not open", null);
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = m_binding.attachVulkanDevice(runtimeToken,
                        m_bootstrap_handles.physicalDeviceHandle(),
                        m_bootstrap_handles.logicalDeviceHandle(),
                        m_bootstrap_handles.graphicsQueueHandle(),
                        m_bootstrap_handles.graphicsQueueFamilyIndex(), response);
            } catch (BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding
                    .RenderingInvocationException invocationFailure) {
                throw failure("attachDevice", "the attach call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "attachDevice", runtimeToken);
            try {
                m_device_capabilities = readDeviceCapabilities(
                        BarriEww.Core.Rendering.Interoperability.RenderingResponseReader.decode(
                                response));
            } catch (RuntimeException decodeFailure) {
                m_device_capabilities = null;
            }
        }
    }

    /**
     * @note ThreadSafety: Pure function over an immutable response view; visible for tests.
     * Reads the optional device-capability section of a response. A response without it leaves the
     * caller without a device description instead of inventing one.
     *
     * @param BarriEww.Core.Rendering.Interoperability.RenderingResponseView view Decoded response
     * @return BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities Reported
     *         capabilities, or null when the section is absent or malformed
     */
    static BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
            readDeviceCapabilities(
                BarriEww.Core.Rendering.Interoperability.RenderingResponseView view) {
        if (view.findSection(BarriEww.Core.Rendering.Interoperability.RenderingResponseView
                .m_section_device_capabilities).isEmpty()) {
            return null;
        }
        try {
            return BarriEww.Core.Rendering.Interoperability.RenderingResponseReader
                    .readDeviceCapabilities(view);
        } catch (BarriEww.Core.Rendering.Foundation.RenderingOperationException | RuntimeException
                capabilityFailure) {
            return null;
        }
    }

    @Override
    public BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
            getDeviceCapabilities() {
        return m_device_capabilities;
    }

    @Override
    public BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport createFrameTransport(
            long runtimeToken) {
        return new BarriEww.Core.Rendering.Interoperability.NativeRenderingFrameTransport(
                m_native_library_path, runtimeToken);
    }

    @Override
    public void importExternalImage(long runtimeToken, long registrationToken, long imageHandle,
                                    int neutralFormat, int width, int height, int initialLayout)
            throws RenderingOperationException {
        if (m_binding == null) {
            throw failure("importExternalImage", "the native library is not open", null);
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = m_binding.importExternalImage(runtimeToken, registrationToken,
                    imageHandle, neutralFormat, width, height, initialLayout, response);
            } catch (BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding
                    .RenderingInvocationException invocationFailure) {
                throw failure("importExternalImage", "the import call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "importExternalImage", runtimeToken);
        }
    }

    @Override
    public void drainRuntime(long runtimeToken, long timeoutNanoseconds)
            throws RenderingOperationException {
        if (m_binding == null) {
            throw failure("drainRuntime", "the native library is not open", null);
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = m_binding.drainRenderingRuntime(runtimeToken,
                        timeoutNanoseconds, response);
            } catch (BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding
                    .RenderingInvocationException invocationFailure) {
                throw failure("drainRuntime", "the drain call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "drainRuntime", runtimeToken);
        }
    }

    @Override
    public void destroyRuntime(long runtimeToken) throws RenderingOperationException {
        if (m_binding == null) {
            throw failure("destroyRuntime", "the native library is not open", null);
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(m_response_byte_capacity, 8L);
            final int operationStatus;
            try {
                operationStatus = m_binding.destroyRenderingRuntime(runtimeToken, response);
            } catch (BarriEww.Core.Rendering.Interoperability.NativeRenderingProtocolBinding
                    .RenderingInvocationException invocationFailure) {
                throw failure("destroyRuntime", "the destroy call failed", invocationFailure);
            }
            requireSuccess(response, operationStatus, "destroyRuntime", runtimeToken);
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
     * @return long Bounded drain budget this transport closes with
     */
    public long getDrainTimeoutNanoseconds() {
        return m_drain_timeout_nanoseconds;
    }

    private long requireSuccess(MemorySegment response, int operationStatus, String operationName,
                                long runtimeToken) throws RenderingOperationException {
        if (operationStatus != RenderingResponseView.m_operation_status_success
            && operationStatus != RenderingResponseView.m_operation_status_operation_failed) {
            throw failure(operationName,
                    "boundary returned operation status " + operationStatus, null);
        }
        final RenderingResponseView responseView;
        try {
            responseView = RenderingResponseReader.decode(response);
        } catch (RuntimeException decodeFailure) {
            throw failure(operationName, "the response could not be decoded", decodeFailure);
        }
        if (!responseView.isSuccess()) {
            String detail = operationName;
            try {
                detail = RenderingResponseReader.readDetailText(responseView);
            } catch (RuntimeException ignoredDetailFailure) {
                /* The status alone still identifies the failure. */
            }
            throw failure(operationName, "boundary reported: " + detail, null);
        }
        return runtimeToken == 0L ? responseView.getRuntimeToken() : runtimeToken;
    }

    private RenderingOperationException failure(String operationName, String detail,
                                                Throwable cause) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INTERNAL_FAILURE, null, 0L, null, operationName, detail,
                cause));
    }
}
