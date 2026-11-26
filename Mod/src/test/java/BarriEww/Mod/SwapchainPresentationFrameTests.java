package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationAcquiredImage;
import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Interoperability.FrameProgress;
import BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities;
import BarriEww.Core.Rendering.Interoperability.RenderingFormatCapabilities;
import BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.lwjgl.vulkan.VK10;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @note ThreadSafety: Each test owns its fake transport and host; no shared state.
 * Verifies the swapchain presentation frame decides correctly without a native library or a GPU.
 */
final class SwapchainPresentationFrameTests {
    private static final Logger m_logger = LoggerFactory.getLogger("Barri-Eww-Test");
    private static final PresentationBootstrapHandles m_handles =
        new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);
    private static final long m_image_handle = 0x6002L;

    private static PresentationAcquiredImage createImage() {
        return new PresentationAcquiredImage(m_image_handle, 2, 64, 32, 2);
    }

    private static RenderingDeviceCapabilities createReportedCapabilities() {
        return new RenderingDeviceCapabilities(7L, 0, 16384, 3L, 8, 1L << 30, 256L, 16L,
            1L | 2L, 0, 2, List.of(
                new RenderingFormatCapabilities(1, 0b1, 2L, true, false),
                new RenderingFormatCapabilities(2, 0b1, 2L, true, false)));
    }

    /** Transport that records calls and scripts one frame outcome. */
    private static final class FakeTransport implements RenderingRuntimeTransport {
        private final List<String> m_calls = new ArrayList<>();
        private RenderingDeviceCapabilities m_device_capabilities = createReportedCapabilities();
        private int m_native_state = FrameProgress.m_native_state_completed;
        private FakeFrameTransport m_last_frame_transport;

        @Override
        public long createRuntime() {
            m_calls.add("create");
            return 77L;
        }

        @Override
        public void attachDevice(long runtimeToken) {
            m_calls.add("attach:" + runtimeToken);
        }

        @Override
        public RenderingDeviceCapabilities getDeviceCapabilities() {
            return m_device_capabilities;
        }

        @Override
        public void importExternalImage(long runtimeToken, long registrationToken,
                                        long imageHandle, int neutralFormat, int width,
                                        int height, int initialLayout) {
            m_calls.add("import:" + registrationToken + ":" + imageHandle + ":" + neutralFormat
                + ":" + width + "x" + height + ":" + initialLayout);
        }

        @Override
        public RenderingFrameTransport createFrameTransport(long runtimeToken) {
            m_calls.add("frame-transport:" + runtimeToken);
            m_last_frame_transport = new FakeFrameTransport(m_native_state);
            return m_last_frame_transport;
        }

        @Override
        public void drainRuntime(long runtimeToken, long timeoutNanoseconds) {
            m_calls.add("drain:" + runtimeToken);
        }

        @Override
        public void destroyRuntime(long runtimeToken) {
            m_calls.add("destroy:" + runtimeToken);
        }

        @Override
        public void close() {
            m_calls.add("close");
        }
    }

    /** Frame transport that reports one scripted terminal state and optionally fails to close. */
    private static final class FakeFrameTransport implements RenderingFrameTransport {
        private final int m_native_state;
        private boolean m_close_fails;
        private boolean m_is_closed;

        private FakeFrameTransport(int nativeState) {
            m_native_state = nativeState;
        }

        @Override
        public void close() {
            m_is_closed = true;
            if (m_close_fails) {
                throw new IllegalStateException("Injected frame transport close failure");
            }
        }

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
        public FrameProgress pollExecution(long runtimeToken, long ticketToken,
                                           long afterReceiptSequence) {
            return new FrameProgress(m_native_state, 1L, new byte[0]);
        }

        @Override
        public void releaseExecution(long runtimeToken, long ticketToken) {
        }

        @Override
        public void releaseFrameResources(long runtimeToken, long frameTableToken) {
        }
    }

    private static RenderingRuntimeHost createHost(FakeTransport transport) {
        return new RenderingRuntimeHost(transport, m_handles, m_logger, 1000000L);
    }

    @Test
    void openRetainsTheVerifiedDeviceCapabilities() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);

        assertTrue(host.open());
        DeviceCapabilities capabilities = host.getDeviceCapabilities();
        assertNotNull(capabilities);
        assertEquals(7L, capabilities.getDeviceGeneration());
        assertTrue(capabilities.isDynamicRenderingEnabled());
        assertTrue(capabilities.isSynchronizationTwoEnabled());
        assertEquals(2, capabilities.getFormatCapabilities().size());
        assertEquals(2L, capabilities.getFormatCapabilities().get(2).getSupportedUsageBits());
        host.close();

        /* A transport that reports nothing leaves the host without a device description. */
        FakeTransport silentTransport = new FakeTransport();
        silentTransport.m_device_capabilities = null;
        RenderingRuntimeHost silentHost = createHost(silentTransport);
        assertTrue(silentHost.open());
        assertNull(silentHost.getDeviceCapabilities());
        silentHost.close();
    }

    @Test
    void renderRejectsIncompleteImagesWithoutTouchingTheRuntime() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        transport.m_calls.clear();

        assertFalse(SwapchainPresentationFrame.render(null, createImage(), 1L));
        assertFalse(SwapchainPresentationFrame.render(host, null, 1L));
        assertFalse(SwapchainPresentationFrame.render(host,
            new PresentationAcquiredImage(0L, 0, 64, 32, 2), 1L));
        assertFalse(SwapchainPresentationFrame.render(host,
            new PresentationAcquiredImage(m_image_handle, 2, 0, 32, 2), 1L));
        assertFalse(SwapchainPresentationFrame.render(host,
            new PresentationAcquiredImage(m_image_handle, 2, 64, 0, 2), 1L));
        /* An unknown neutral format cannot be described as a resource. */
        assertFalse(SwapchainPresentationFrame.render(host,
            new PresentationAcquiredImage(m_image_handle, 2, 64, 32, 0), 1L));

        assertTrue(transport.m_calls.isEmpty());
        host.close();
    }

    @Test
    void renderStopsWithoutADeviceDescription() {
        FakeTransport transport = new FakeTransport();
        transport.m_device_capabilities = null;
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        transport.m_calls.clear();

        assertFalse(SwapchainPresentationFrame.render(host, createImage(), 1L));

        assertTrue(transport.m_calls.isEmpty());
        host.close();
    }

    @Test
    void renderStopsWhenTheImageCannotBeImported() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        /* A closed host refuses the import, which is the failure this branch contains. */
        host.close();

        assertFalse(SwapchainPresentationFrame.render(host, createImage(), 1L));
    }

    @Test
    void renderWritesTheAcquiredImageAndReusesItsRegistration() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        transport.m_calls.clear();

        assertTrue(SwapchainPresentationFrame.render(host, createImage(), 1L));
        assertTrue(SwapchainPresentationFrame.render(host, createImage(), 2L));

        /* One registration for the image identity, then one frame transport per execution. */
        /* The transport resolves the library once, so it is created once per runtime. */
        assertEquals(List.of("import:" + RenderingRuntimeHost.m_first_registration_token + ":"
                + m_image_handle + ":2:64x32:0", "frame-transport:77"), transport.m_calls);
        assertEquals(RenderingRuntimeHost.m_first_registration_token,
            host.getImportedRegistrationToken());
        assertEquals(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
            SwapchainPresentationFrame.presentedSourceLayout());
        host.close();
    }

    @Test
    void renderContainsAFailingExecution() {
        FakeTransport transport = new FakeTransport();
        transport.m_native_state = FrameProgress.m_native_state_failed;
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        transport.m_calls.clear();

        assertFalse(SwapchainPresentationFrame.render(host, createImage(), 1L));

        assertTrue(transport.m_calls.contains("frame-transport:77"));
        host.close();
    }

    @Test
    void closeReleasesTheFrameTransportCreatedByAFrame() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        assertTrue(SwapchainPresentationFrame.render(host, createImage(), 1L));

        host.close();

        assertNotNull(transport.m_last_frame_transport);
        assertTrue(transport.m_last_frame_transport.m_is_closed);
    }

    @Test
    void closeContainsAFailingFrameTransport() {
        FakeTransport transport = new FakeTransport();
        RenderingRuntimeHost host = createHost(transport);
        assertTrue(host.open());
        assertTrue(SwapchainPresentationFrame.render(host, createImage(), 1L));
        transport.m_last_frame_transport.m_close_fails = true;

        /* A failing transport close is logged, never thrown at Minecraft's teardown. */
        host.close();

        assertTrue(transport.m_last_frame_transport.m_is_closed);
        assertTrue(transport.m_calls.contains("destroy:77"));
    }

    @Test
    void presentationFrameKeepsItsDeclaredOutputAndUnitClearColour() {
        for (double channel : SwapchainPresentationFrame.m_clear_color) {
            assertTrue(channel >= 0.0 && channel <= 1.0);
        }
        assertEquals("swapchain.color", SwapchainPresentationFrame.m_output_name);
        assertTrue(SwapchainPresentationFrame.m_graph_identifier > 0L);
        assertTrue(SwapchainPresentationFrame.m_definition_revision > 0L);
        assertTrue(SwapchainPresentationFrame.m_frame_table_identifier > 0L);
    }
}
