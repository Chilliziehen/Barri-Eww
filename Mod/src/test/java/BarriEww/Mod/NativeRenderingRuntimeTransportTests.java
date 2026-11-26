package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * @note ThreadSafety: Each test owns its transport; the extracted library is opened per instance.
 * Drives the production transport against the real 0.2 boundary. The handles are placeholders, so
 * only create/drain/destroy are exercised; attaching a device needs real handles and is covered by
 * the Native device test instead.
 */
@EnabledIfSystemProperty(named = "barrieww.nativeLibraryPath", matches = ".+")
final class NativeRenderingRuntimeTransportTests {
    private static final PresentationBootstrapHandles m_handles =
        new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);

    private NativeRenderingRuntimeTransport m_transport;

    @AfterEach
    void closeTransport() {
        if (m_transport != null) {
            m_transport.close();
            m_transport = null;
        }
    }

    private NativeRenderingRuntimeTransport createTransport() {
        m_transport = new NativeRenderingRuntimeTransport(
            Path.of(System.getProperty("barrieww.nativeLibraryPath")), m_handles,
            RenderingLimits.createDevelopmentDefaults(), 1L, 1000000L);
        return m_transport;
    }

    @Test
    void createDrainAndDestroyOneRuntimeThroughTheRealBoundary() throws Exception {
        NativeRenderingRuntimeTransport transport = createTransport();

        long runtimeToken = transport.createRuntime();
        assertTrue(runtimeToken > 0L);
        transport.drainRuntime(runtimeToken, 1000000L);
        transport.destroyRuntime(runtimeToken);
        /* The address is consumed: a second destroy is reported, not thrown. */
        assertThrows(RenderingOperationException.class,
            () -> transport.destroyRuntime(runtimeToken));
    }

    @Test
    void callsBeforeTheLibraryIsOpenReportAClearFailure() {
        NativeRenderingRuntimeTransport transport = createTransport();

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
            () -> transport.destroyRuntime(1L));
        assertTrue(failure.getMessage().contains("the native library is not open"));
    }

    @Test
    void closeIsIdempotentAndTheDrainBudgetIsExposed() {
        NativeRenderingRuntimeTransport transport = createTransport();

        assertEquals(1000000L, transport.getDrainTimeoutNanoseconds());
        transport.close();
        transport.close();
    }

    @Test
    void anUnreadableLibraryPathReportsAClearCreateFailure() {
        m_transport = new NativeRenderingRuntimeTransport(Path.of("/nonexistent/libFfm.dylib"),
            m_handles, RenderingLimits.createDevelopmentDefaults(), 1L, 1000000L);

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
            () -> m_transport.createRuntime());
        assertTrue(failure.getMessage().contains("could not be opened"));
    }

    @Test
    void attachAndDrainBeforeTheLibraryIsOpenReportAClearFailure() {
        NativeRenderingRuntimeTransport transport = createTransport();

        assertThrows(RenderingOperationException.class, () -> transport.attachDevice(1L));
        assertThrows(RenderingOperationException.class, () -> transport.drainRuntime(1L, 1L));
    }

    @Test
    void invalidBootstrapHandlesReportAClearCreateFailure() {
        /* Zero handles make the create request itself invalid, so no native call is attempted. */
        PresentationBootstrapHandles emptyHandles = new PresentationBootstrapHandles(0L, 0L, 0L, 0L,
            0L, 0L, 0, 0);
        m_transport = new NativeRenderingRuntimeTransport(
            Path.of(System.getProperty("barrieww.nativeLibraryPath")), emptyHandles,
            RenderingLimits.createDevelopmentDefaults(), 1L, 1000000L);

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
            () -> m_transport.createRuntime());
        assertTrue(failure.getMessage().contains("the create request is invalid"));
    }

    @Test
    void importBeforeTheLibraryIsOpenReportsAClearFailure() {
        NativeRenderingRuntimeTransport transport = createTransport();

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
            () -> transport.importExternalImage(1L, 9001L, 0x1234L, 1, 16, 16, 2));
        assertTrue(failure.getMessage().contains("the native library is not open"));
    }

    @Test
    void importWithoutAnAttachedDeviceReportsTheBoundaryFailure() throws Exception {
        NativeRenderingRuntimeTransport transport = createTransport();
        long runtimeToken = transport.createRuntime();

        /* No device was attached, so the boundary reports it cannot import. */
        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
            () -> transport.importExternalImage(runtimeToken, 9001L, 0x1234L, 1, 16, 16, 2));
        assertTrue(failure.getMessage().contains("importExternalImage"));
        transport.destroyRuntime(runtimeToken);
    }
}
