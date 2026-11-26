package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities;
import BarriEww.Core.Rendering.Interoperability.RenderingResponseReader;
import BarriEww.Core.Rendering.Interoperability.RenderingResponseView;
import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: Each test reads its own fixture copy; no shared state.
 * Verifies the attach-response capability reader against the committed protocol fixtures, which is
 * the only way to exercise it without a GPU.
 */
final class NativeRenderingRuntimeTransportCapabilityTests {
    private static final Path m_fixture_directory = locateFixtureDirectory();

    /**
     * @return Path Directory of the committed protocol fixtures, found by walking up from the
     *         working directory so the test does not depend on how the runner sets it
     */
    private static Path locateFixtureDirectory() {
        Path candidate = Path.of("").toAbsolutePath();
        for (int level = 0; level < 4 && candidate != null; level++) {
            Path fixtures = candidate.resolve(Path.of("TestData", "RenderingProtocol"));
            if (Files.isDirectory(fixtures)) {
                return fixtures;
            }
            candidate = candidate.getParent();
        }
        throw new IllegalStateException("TestData/RenderingProtocol was not found above "
            + Path.of("").toAbsolutePath());
    }

    private static MemorySegment readResponse(String fileName) throws IOException {
        return MemorySegment.ofArray(Files.readAllBytes(m_fixture_directory.resolve(fileName)));
    }

    @Test
    void createResponseCapabilitiesAreReadFromTheAttachSection() throws Exception {
        RenderingResponseView view = RenderingResponseReader.decode(
            readResponse("RuntimeCreateResponseVersionOne.bin"));

        RenderingDeviceCapabilities capabilities =
            NativeRenderingRuntimeTransport.readDeviceCapabilities(view);

        assertNotNull(capabilities);
        assertEquals(7L, capabilities.getDeviceGeneration());
        assertEquals(16384, capabilities.getMaximumImageDimension());
        assertEquals(8, capabilities.getMaximumColorAttachmentCount());
        /* dynamicRendering | synchronization2 are the two enabled bits of this fixture. */
        assertEquals(3L, capabilities.getEnabledFeatureMask());
        assertEquals(2, capabilities.getFormatCapabilities().size());
        assertFalse(capabilities.toDeviceCapabilities().isBufferDeviceAddressEnabled());
    }

    @Test
    void responsesWithoutTheSectionReportNoCapabilities() throws Exception {
        RenderingResponseView readbackView = RenderingResponseReader.decode(
            readResponse("ReadbackResponseVersionOne.bin"));
        RenderingResponseView failureView = RenderingResponseReader.decode(
            readResponse("ExecutionFailureResponseVersionOne.bin"));

        assertNull(NativeRenderingRuntimeTransport.readDeviceCapabilities(readbackView));
        assertNull(NativeRenderingRuntimeTransport.readDeviceCapabilities(failureView));
    }
}
