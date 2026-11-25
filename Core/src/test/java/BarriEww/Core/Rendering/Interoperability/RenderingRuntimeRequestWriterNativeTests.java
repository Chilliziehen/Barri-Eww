package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Proves the production create builder is accepted by the real Native runtime, not only by the
 * golden generator.
 */
@Tag("nativeIntegration")
class RenderingRuntimeRequestWriterNativeTests {

    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void builtCreateRequestCreatesAndDestroysOneRuntimeThroughNativeCalls() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        /* The handles are placeholders: this test proves the encoded request, not a real device. */
        PresentationBootstrapHandles handles = new PresentationBootstrapHandles(11L, 22L, 33L, 44L,
                55L, 55L, 0, 0);
        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(handles,
                RenderingLimits.createDevelopmentDefaults());

        NativeRenderingProtocolBinding binding =
                NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(4096L, 8L);

            assertEquals(0, binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);
            assertTrue(runtimeToken > 0L);
            assertEquals(0, binding.destroyRenderingRuntime(runtimeToken, response));
            assertEquals(3, binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }
}
