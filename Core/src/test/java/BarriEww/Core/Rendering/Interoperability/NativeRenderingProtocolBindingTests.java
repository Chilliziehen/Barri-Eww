package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Real Java-to-Native FFM tests of the 0.2 rendering runtime exports. */
@Tag("nativeIntegration")
class NativeRenderingProtocolBindingTests {

    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void boundaryCreatesAndDestroysOneRuntimeThroughNativeCalls() throws Exception {
        NativeRenderingProtocolBinding binding = openBinding();
        byte[] createRequestBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request,
                    ValueLayout.JAVA_BYTE, 0L, createRequestBytes.length);
            MemorySegment response = arena.allocate(4096L, 8L);

            int createStatus = binding.createRenderingRuntime(request, response);

            assertEquals(0, createStatus);
            assertEquals(RenderingResponseView.m_response_magic,
                    response.get(m_integer_layout, 0L));
            long runtimeToken = response.get(m_long_layout, 32L);
            assertTrue(runtimeToken > 0L);
            RenderingResponseView responseView = RenderingResponseReader.decode(response);
            assertTrue(responseView.isSuccess());

            int destroyStatus = binding.destroyRenderingRuntime(runtimeToken, response);
            assertEquals(0, destroyStatus);
            int secondDestroyStatus = binding.destroyRenderingRuntime(runtimeToken, response);
            assertEquals(3, secondDestroyStatus);
        } finally {
            binding.close();
        }
    }

    @Test
    void boundaryRejectsMalformedCreateRequestsThroughNativeCalls() throws Exception {
        NativeRenderingProtocolBinding binding = openBinding();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(64L, 8L);
            MemorySegment response = arena.allocate(512L, 8L);

            assertEquals(1, binding.createRenderingRuntime(request, response));
            assertEquals(3, binding.realizeRenderingFrame(12345L, request, response));
            assertEquals(3, binding.pollRenderingExecution(12345L, 67890L, 0L, response));
        } finally {
            binding.close();
        }
    }

    @Test
    void everyEntryPointReportsAStaleTokenThroughNativeCalls() throws Exception {
        NativeRenderingProtocolBinding binding = openBinding();
        byte[] createRequestBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request,
                    ValueLayout.JAVA_BYTE, 0L, createRequestBytes.length);
            MemorySegment response = arena.allocate(4096L, 8L);
            assertEquals(0, binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            long unknownToken = 0xDEADBEEFL;
            assertEquals(3, binding.realizeRenderingFrame(unknownToken, request, response));
            assertEquals(1, binding.realizeRenderingFrame(runtimeToken, request, response));
            long unknownTicket = unknownToken;
            assertEquals(3, binding.enqueueRenderingFrame(unknownTicket, request, response));
            assertEquals(3, binding.pollRenderingExecution(runtimeToken, unknownTicket, 0L,
                    response));
            assertEquals(3, binding.submitReadyRenderingExecution(runtimeToken, unknownTicket,
                    0L, response));
            assertEquals(3, binding.cancelRenderingExecution(runtimeToken, unknownTicket,
                    response));
            assertEquals(3, binding.releaseRenderingExecution(runtimeToken, unknownTicket,
                    response));
            assertEquals(3, binding.releaseRenderingFrameResources(runtimeToken, unknownTicket,
                    response));
            assertEquals(0, binding.drainRenderingRuntime(runtimeToken, 1000000L, response));
            assertEquals(0, binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
            binding.close();
        }
    }

    @Test
    void bindingRejectsRelativeOrMissingLibraries() {
        assertThrows(java.io.IOException.class,
                () -> NativeRenderingProtocolBinding.open(Path.of("relative.dylib")));
        assertThrows(java.io.IOException.class, () -> NativeRenderingProtocolBinding.open(
                Path.of("/nonexistent/libBarriEwwNativeFfm.dylib")));
    }

    private static NativeRenderingProtocolBinding openBinding() throws Exception {
        String libraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(libraryPath != null && !libraryPath.isBlank(),
                "barrieww.nativeLibraryPath must be provided by the nativeIntegrationTest task");
        return NativeRenderingProtocolBinding.open(Path.of(libraryPath));
    }

    @Test
    void attachVulkanDeviceValidatesTokensAndHandlesThroughNativeCalls() throws Exception {
        NativeRenderingProtocolBinding binding = openBinding();
        byte[] createRequestBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(4096L, 8L);
            assertEquals(0, binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            /* A stale token is rejected before any handle is looked at. */
            assertEquals(3, binding.attachVulkanDevice(12345L, 1L, 2L, 3L, 0, response));
            /* Null handles are reported as an argument error by the device binding. */
            assertEquals(1, binding.attachVulkanDevice(runtimeToken, 0L, 0L, 0L, 0, response));

            assertEquals(0, binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }

    @Test
    void importExternalImageValidatesTokensHandlesAndAttachment() throws Exception {
        NativeRenderingProtocolBinding binding = openBinding();
        byte[] createRequestBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(4096L, 8L);
            assertEquals(0, binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            /* Unknown runtime token is rejected before the device attachment is even consulted. */
            assertEquals(3, binding.importExternalImage(999L, 1L, 1L, 1, 16, 16, 2, response));
            /* Without an attached device the runtime reports it cannot import. */
            assertEquals(5, binding.importExternalImage(runtimeToken, 1L, 1L, 1, 16, 16, 2,
                    response));

            assertEquals(0, binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }
}
