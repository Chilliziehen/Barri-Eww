package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Drives the production frame transport against the real 0.2 boundary. Only the failure paths are
 * reachable here: realizing needs a device, so a runtime created from placeholder handles reports
 * the boundary's own failure and the transport must surface it.
 */
@Tag("nativeIntegration")
class NativeRenderingFrameTransportTests {

    private static Path nativeLibraryPath() {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        return Path.of(nativeLibraryPath);
    }

    private static long createRuntime() throws Exception {
        PresentationBootstrapHandles handles = new PresentationBootstrapHandles(11L, 22L, 33L, 44L,
                55L, 55L, 0, 0);
        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(handles,
                RenderingLimits.createDevelopmentDefaults());
        NativeRenderingProtocolBinding binding = NativeRenderingProtocolBinding.open(
                nativeLibraryPath());
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(0, binding.createRenderingRuntime(request, response));
            return response.get(ValueLayout.JAVA_LONG_UNALIGNED.withOrder(
                    java.nio.ByteOrder.LITTLE_ENDIAN), 32L);
        } finally {
            binding.close();
        }
    }

    private static void destroyRuntime(long runtimeToken) throws Exception {
        NativeRenderingProtocolBinding binding = NativeRenderingProtocolBinding.open(
                nativeLibraryPath());
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment response = arena.allocate(65536L, 8L);
            binding.destroyRenderingRuntime(runtimeToken, response);
        } finally {
            binding.close();
        }
    }

    @Test
    void transportRejectsRelativePathsAndMissingTokens() {
        assertThrows(IllegalArgumentException.class,
                () -> new NativeRenderingFrameTransport(Path.of("libFfm.dylib"), 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new NativeRenderingFrameTransport(nativeLibraryPath(), 0L));
    }

    @Test
    void transportReportsUnopenableLibraries() {
        NativeRenderingFrameTransport transport = new NativeRenderingFrameTransport(
                Path.of("/nonexistent/libFfm.dylib"), 1L);
        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> transport.realizeFrame(1L, new byte[] {1, 2, 3, 4}));
        assertTrue(failure.getMessage().contains("could not be opened"));
        transport.close();
    }

    @Test
    void transportRejectsEmptyAndOversizedRequests() throws Exception {
        long runtimeToken = createRuntime();
        NativeRenderingFrameTransport transport = new NativeRenderingFrameTransport(
                nativeLibraryPath(), runtimeToken);
        try {
            assertThrows(RenderingOperationException.class,
                    () -> transport.realizeFrame(runtimeToken, new byte[0]));
            assertThrows(RenderingOperationException.class,
                    () -> transport.enqueueFrame(runtimeToken, new byte[1_000_000]));
        } finally {
            transport.close();
            destroyRuntime(runtimeToken);
        }
    }

    @Test
    void everyFrameOperationReportsTheBoundaryFailure() throws Exception {
        long runtimeToken = createRuntime();
        NativeRenderingFrameTransport transport = new NativeRenderingFrameTransport(
                nativeLibraryPath(), runtimeToken);
        byte[] someRequest = new byte[] {1, 2, 3, 4, 5, 6, 7, 8};
        try {
            /* No device was attached, so realization fails inside the boundary. */
            assertThrows(RenderingOperationException.class,
                    () -> transport.realizeFrame(runtimeToken, someRequest));
            assertThrows(RenderingOperationException.class,
                    () -> transport.enqueueFrame(runtimeToken, someRequest));
            assertThrows(RenderingOperationException.class,
                    () -> transport.submitReady(runtimeToken, 12345L));
            assertThrows(RenderingOperationException.class,
                    () -> transport.pollExecution(runtimeToken, 12345L, 0L));
            assertEquals(runtimeToken, transport.getRuntimeToken());
        } finally {
            transport.close();
            destroyRuntime(runtimeToken);
        }
    }
}
