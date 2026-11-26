package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @note ThreadSafety: Each test owns its fake transport and host; no shared state.
 * Verifies the rendering host decides correctly without any native library or GPU.
 */
final class RenderingRuntimeHostTests {
    private static final Logger m_logger = LoggerFactory.getLogger("Barri-Eww-Test");
    private static final PresentationBootstrapHandles m_handles =
        new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);

    private static final class FakeTransport implements RenderingRuntimeTransport {
        private final List<String> m_calls = new ArrayList<>();
        private long m_create_result = 77L;
        private boolean m_create_fails;
        private boolean m_attach_fails;
        private boolean m_drain_fails;
        private boolean m_destroy_fails;
        private boolean m_import_fails;
        private BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
            m_device_capabilities;

        @Override
        public long createRuntime() throws RenderingOperationException {
            m_calls.add("create");
            if (m_create_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "create", "fake create failure", null));
            }
            return m_create_result;
        }

        @Override
        public void attachDevice(long runtimeToken) throws RenderingOperationException {
            m_calls.add("attach:" + runtimeToken);
            if (m_attach_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "attach", "fake attach failure", null));
            }
        }

        @Override
        public BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport createFrameTransport(
                long runtimeToken) {
            m_calls.add("frame-transport:" + runtimeToken);
            return new FakeFrameTransport();
        }

        @Override
        public BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
                getDeviceCapabilities() {
            return m_device_capabilities;
        }

        @Override
        public void importExternalImage(long runtimeToken, long registrationToken, long imageHandle,
                                        int neutralFormat, int width, int height,
                                        int initialLayout) {
            m_calls.add("import:" + registrationToken);
            if (m_import_fails) {
                throw new IllegalStateException("fake import failure");
            }
        }

        @Override
        public void drainRuntime(long runtimeToken, long timeoutNanoseconds)
                throws RenderingOperationException {
            m_calls.add("drain:" + runtimeToken);
            if (m_drain_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "drain", "fake drain failure", null));
            }
        }

        @Override
        public void destroyRuntime(long runtimeToken) throws RenderingOperationException {
            m_calls.add("destroy:" + runtimeToken);
            if (m_destroy_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "destroy", "fake destroy failure", null));
            }
        }

        @Override
        public void close() {
            m_calls.add("close");
        }
    }

    /** Frame transport that reports one completed execution with fixed readback bytes. */
    private static final class FakeFrameTransport
            implements BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport {
        private final byte[] m_readback_bytes = {9, 8, 7, 6};

        @Override
        public long realizeFrame(long runtimeToken, byte[] request) {
            return 501L;
        }

        @Override
        public long enqueueFrame(long runtimeToken, byte[] request) {
            return 601L;
        }

        @Override
        public void submitReady(long runtimeToken, long ticketToken) {
        }

        @Override
        public BarriEww.Core.Rendering.Interoperability.FrameProgress pollExecution(
                long runtimeToken, long ticketToken, long afterReceiptSequence) {
            return new BarriEww.Core.Rendering.Interoperability.FrameProgress(
                BarriEww.Core.Rendering.Interoperability.FrameProgress.m_native_state_completed,
                2L, m_readback_bytes);
        }

        @Override
        public void releaseExecution(long runtimeToken, long ticketToken) {
        }

        @Override
        public void releaseFrameResources(long runtimeToken, long frameTableToken) {
        }
    }

    @Test
    void openCreatesThenAttachesAndCloseDrainsBeforeDestroy() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);

        assertTrue(host.open());
        assertTrue(host.isOpen());
        assertEquals(77L, host.getRuntimeToken());
        assertEquals(List.of("create", "attach:77"), transport.m_calls);

        host.close();
        assertEquals(List.of("create", "attach:77", "drain:77", "destroy:77", "close"),
            transport.m_calls);
        assertFalse(host.isOpen());
    }

    @Test
    void failedCreateDisablesTheHostWithoutAttaching() {
        FakeTransport transport = new FakeTransport();
        transport.m_create_fails = true;
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);

        assertFalse(host.open());
        assertTrue(host.isDisabled());
        assertFalse(host.isOpen());
        assertEquals(List.of("create"), transport.m_calls);
        /* A disabled host never retries. */
        assertFalse(host.open());
        assertEquals(List.of("create"), transport.m_calls);
    }

    @Test
    void failedAttachDestroysTheCreatedRuntime() {
        FakeTransport transport = new FakeTransport();
        transport.m_attach_fails = true;
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);

        assertFalse(host.open());
        assertTrue(host.isDisabled());
        assertEquals(List.of("create", "attach:77", "destroy:77"), transport.m_calls);
    }

    @Test
    void openIsRefusedWhenAlreadyOpenOrAlreadyClosed() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);

        assertTrue(host.open());
        /* A second open keeps the existing runtime instead of creating another one. */
        assertTrue(host.open());
        assertEquals(List.of("create", "attach:77"), transport.m_calls);

        host.close();
        assertFalse(host.open());
        assertEquals(List.of("create", "attach:77", "drain:77", "destroy:77", "close"),
            transport.m_calls);
    }

    @Test
    void openRejectsACreateThatReturnsNoToken() {
        FakeTransport transport = new FakeTransport();
        transport.m_create_result = 0L;
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);

        assertFalse(host.open());
        assertTrue(host.isDisabled());
        assertEquals(List.of("create"), transport.m_calls);
    }

    @Test
    void closeIsIdempotent() {        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        assertTrue(host.open());

        host.close();
        host.close();

        assertEquals(List.of("create", "attach:77", "drain:77", "destroy:77", "close"),
            transport.m_calls);
    }

    @Test
    void registryClosesEveryTrackedHostOnce() {
        RenderingRuntimeHostRegistry.clearForTest();
        FakeTransport firstTransport = new FakeTransport();
        FakeTransport secondTransport = new FakeTransport();
        RenderingRuntimeHost first = new RenderingRuntimeHost(firstTransport, m_handles, m_logger,
            1000000L);
        RenderingRuntimeHost second = new RenderingRuntimeHost(secondTransport, m_handles, m_logger,
            1000000L);
        assertTrue(first.open());
        assertTrue(second.open());
        RenderingRuntimeHostRegistry.register(first);
        RenderingRuntimeHostRegistry.register(second);
        assertEquals(2, RenderingRuntimeHostRegistry.getRegisteredCount());

        assertEquals(2, RenderingRuntimeHostRegistry.closeAll());
        assertEquals(0, RenderingRuntimeHostRegistry.getRegisteredCount());
        assertEquals(List.of("create", "attach:77", "drain:77", "destroy:77", "close"),
            firstTransport.m_calls);
        /* A second pass closes nothing. */
        assertEquals(0, RenderingRuntimeHostRegistry.closeAll());
    }

    @Test
    void factoryRegistersOnSuccessAndClosesOnFailure() {
        RenderingRuntimeHostRegistry.clearForTest();
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = RenderingRuntimeHostFactory.createAndOpen(m_handles, m_logger,
            () -> transport);
        assertEquals(1, RenderingRuntimeHostRegistry.getRegisteredCount());
        assertEquals(77L, host.getRuntimeToken());

        assertTrue(RenderingRuntimeHostFactory.closeQuietly(host, m_logger));
        assertEquals(0, RenderingRuntimeHostRegistry.getRegisteredCount());
        /* Closing null is a no-op so both teardown hooks may call it. */
        assertFalse(RenderingRuntimeHostFactory.closeQuietly(null, m_logger));
    }

    @Test
    void factoryReturnsNullWhenTheTransportCannotBeBuiltOrOpened() {
        RenderingRuntimeHostRegistry.clearForTest();
        assertNull(RenderingRuntimeHostFactory.createAndOpen(m_handles, m_logger,
            () -> {
                throw new IllegalStateException("fake construction failure");
            }));

        FakeTransport failingTransport = new FakeTransport();
        failingTransport.m_create_fails = true;
        assertNull(RenderingRuntimeHostFactory.createAndOpen(m_handles, m_logger,
            () -> failingTransport));
        assertEquals(0, RenderingRuntimeHostRegistry.getRegisteredCount());
    }

    @Test
    void closeLogsDrainAndDestroyFailuresWithoutThrowing() {
        FakeTransport transport = new FakeTransport();
        transport.m_drain_fails = true;
        transport.m_destroy_fails = true;
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        assertTrue(host.open());

        host.close();

        assertEquals(List.of("create", "attach:77", "drain:77", "destroy:77", "close"),
            transport.m_calls);
        assertFalse(host.isOpen());
    }

    @Test
    void hostRejectsANonPositiveDrainBudget() {
        FakeTransport transport = new FakeTransport();
        assertThrows(IllegalArgumentException.class,
            () -> new RenderingRuntimeHost(transport, m_handles, m_logger, 0L));
    }

    @Test
    void executeHostColorFrameDrivesTheRuntimesFrameTransport() throws Exception {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        BarriEww.Core.Rendering.Interoperability.HostColorFrame frame =
            BarriEww.Core.Rendering.Interoperability.HostColorFrame.prepare(1601L, 1L,
                new BarriEww.Core.Rendering.Foundation.ExecutionIdentity(1601L, 1L, 1L, 0L),
                BarriEww.Core.CommandStream.CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16,
                new double[] {0.25, 0.5, 0.75, 1.0}, "host.readback", 9001L,
                new BarriEww.Core.Rendering.Foundation.DeviceCapabilities(1L, 0, 0b111L, 8192, 8,
                    1073741824L, 256L, 16L, true, true, true, false, false, false,
                    Map.of(7, new BarriEww.Core.Rendering.Foundation.FormatCapabilities(7, 0b11L,
                        0b10, true, false))),
                BarriEww.Core.Rendering.Foundation.RenderingLimits.createDevelopmentDefaults(),
                1L);

        assertThrows(RenderingOperationException.class, () -> host.executeHostColorFrame(frame));

        assertTrue(host.open());
        byte[] readbackBytes = host.executeHostColorFrame(frame);
        assertArrayEquals(new byte[] {9, 8, 7, 6}, readbackBytes);
        assertTrue(transport.m_calls.contains("frame-transport:77"));
        host.close();
    }
}
