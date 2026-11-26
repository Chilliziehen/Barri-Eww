package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Prepares a host colour frame and drives it through a fake frame transport. */
class HostColorFrameTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(1401L, 1L, 1L, 0L);
    private static final int m_width = 16;
    private static final int m_height = 16;
    private static final long m_readback_byte_count = (long) m_width * m_height * 4L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static HostColorFrame prepareFrame(long registrationToken) throws Exception {
        return HostColorFrame.prepare(1401L, 1L, m_execution_identity,
                CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height,
                new double[] {0.25, 0.5, 0.75, 1.0}, "host.readback", registrationToken,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(), 1L);
    }

    private static HostColorFrame preparePresentationFrame(long registrationToken)
            throws Exception {
        return HostColorFrame.preparePresentation(1402L, 1L, m_execution_identity,
                CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height,
                new double[] {0.1, 0.2, 0.3, 1.0}, "host.present", registrationToken,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(), 1L);
    }

    /** Fake transport that replays one scripted progress snapshot. */
    private static final class FakeTransport implements RenderingFrameTransport {
        private final Deque<FrameProgress> m_progress = new ArrayDeque<>();
        private final java.util.List<String> m_events = new java.util.ArrayList<>();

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
            return m_progress.isEmpty()
                ? new FrameProgress(FrameProgress.m_native_state_completed, 1L, new byte[0])
                : m_progress.removeFirst();
        }
        @Override
        public void releaseExecution(long runtimeToken, long ticketToken) {
            m_events.add("release-ticket:" + ticketToken);
        }

        @Override
        public void releaseFrameResources(long runtimeToken, long frameTableToken) {
            m_events.add("release-table:" + frameTableToken);
        }

    }

    @Test
    void preparedFrameBorrowsTheHostImageAndClearsIt() throws Exception {
        HostColorFrame frame = prepareFrame(9001L);

        assertEquals(HostColorFrame.OutputMode.READBACK, frame.getOutputMode());
        assertTrue(frame.isBorrowed());
        assertEquals(ResourceOwnership.BORROWED,
                frame.getRequestBatch().getEntries().get(0).getDescription().getOwnership());
        assertEquals(9001L, frame.getRegistrationToken());
        assertEquals(9001L,
                frame.getRequestBatch().getEntries().get(0).getExternalRegistrationIdentifier());
        assertTrue(frame.hasClearScope());
        assertTrue(frame.isClearedOnWrite());
        assertTrue(frame.hasReadbackOutput());
        assertTrue(frame.isGraphicsOnly());
        assertTrue(frame.isScopeOnlyBatch());
        assertEquals("host.readback", frame.getReadback().getOutputName());
        assertEquals((int) m_readback_byte_count, frame.getReadback().getByteCount());
    }

    @Test
    void executeReturnsTheBytesTheRuntimeCopied() throws Exception {
        HostColorFrame frame = prepareFrame(9001L);
        FakeTransport transport = new FakeTransport();
        byte[] expectedBytes = new byte[(int) m_readback_byte_count];
        java.util.Arrays.fill(expectedBytes, (byte) 0x3C);
        transport.m_progress.add(new FrameProgress(FrameProgress.m_native_state_completed, 2L,
                expectedBytes));

        byte[] readbackBytes = frame.execute(new RenderingFrameExecutor(transport, 9L, 8L));

        assertArrayEquals(expectedBytes, readbackBytes);
    }

    @Test
    void prepareRejectsAnAbsentRegistrationToken() {
        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> prepareFrame(0L));
        assertTrue(failure.getMessage().contains("registration token"));
        RenderingOperationException presentationFailure = assertThrows(
                RenderingOperationException.class, () -> preparePresentationFrame(0L));
        assertTrue(presentationFailure.getMessage().contains("registration token"));
    }

    @Test
    void preparedPresentationFrameDeclaresOnlyAPresentationOutput() throws Exception {
        HostColorFrame frame = preparePresentationFrame(9002L);

        assertEquals(HostColorFrame.OutputMode.PRESENTATION, frame.getOutputMode());
        assertTrue(frame.isBorrowed());
        assertEquals(9002L,
                frame.getRequestBatch().getEntries().get(0).getExternalRegistrationIdentifier());
        /* A presentation frame is never copied, so it asks for no transfer-source use. */
        assertEquals(java.util.Set.of(
                        BarriEww.Core.Rendering.Resources.ResourceUsage.COLOR_ATTACHMENT),
                frame.getRequestBatch().getEntries().get(0).getDescription().getUsage());
        assertEquals(1, frame.getFramePlan().getOutputDeclarations().size());
        assertEquals("host.present", frame.getFramePlan().getOutputDeclarations().get(0)
                .getOutputName());
        assertEquals(BarriEww.Core.Rendering.Graph.GraphOutputKind.PRESENTATION,
                frame.getFramePlan().getOutputDeclarations().get(0).getOutputKind());
        assertFalse(frame.hasReadbackOutput());
        assertNull(frame.getReadback());
        assertTrue(frame.hasClearScope());
        assertTrue(frame.isClearedOnWrite());
        assertTrue(frame.isGraphicsOnly());
        assertTrue(frame.isScopeOnlyBatch());
    }

    @Test
    void executeOfAPresentationFrameReturnsNoBytes() throws Exception {
        HostColorFrame frame = preparePresentationFrame(9002L);

        byte[] readbackBytes = frame.execute(
                new RenderingFrameExecutor(new FakeTransport(), 9L, 8L));

        assertEquals(0, readbackBytes.length);
    }

    @Test
    void readbackBytesAreComparedToTheClearColourAtEightBitPrecision() throws Exception {
        HostColorFrame frame = prepareFrame(9001L);
        byte[] clearColourBytes = new byte[(int) m_readback_byte_count];
        /* 0.25 -> 64, 0.5 -> 128, 0.75 -> 191, 1.0 -> 255, the byte pattern the device produces. */
        for (int texelOffset = 0; texelOffset < clearColourBytes.length; texelOffset += 4) {
            clearColourBytes[texelOffset] = (byte) 64;
            clearColourBytes[texelOffset + 1] = (byte) 128;
            clearColourBytes[texelOffset + 2] = (byte) 191;
            clearColourBytes[texelOffset + 3] = (byte) 255;
        }

        assertTrue(HostColorFrame.matchesClearColor(clearColourBytes,
                new double[] {0.25, 0.5, 0.75, 1.0}));
        assertEquals(m_width * m_height,
                HostColorFrame.countMatchingTexels(clearColourBytes,
                        new double[] {0.25, 0.5, 0.75, 1.0}));

        clearColourBytes[0] = (byte) 63;
        assertFalse(HostColorFrame.matchesClearColor(clearColourBytes,
                new double[] {0.25, 0.5, 0.75, 1.0}));
        assertEquals(m_width * m_height - 1,
                HostColorFrame.countMatchingTexels(clearColourBytes,
                        new double[] {0.25, 0.5, 0.75, 1.0}));

        assertFalse(HostColorFrame.matchesClearColor(new byte[0],
                new double[] {0.25, 0.5, 0.75, 1.0}));
        assertFalse(HostColorFrame.matchesClearColor(null,
                new double[] {0.25, 0.5, 0.75, 1.0}));
        assertThrows(IllegalArgumentException.class,
                () -> HostColorFrame.countMatchingTexels(new byte[3],
                        new double[] {0.0, 0.0, 0.0, 1.0}));
        assertThrows(IllegalArgumentException.class,
                () -> HostColorFrame.countMatchingTexels(new byte[4], new double[] {0.0, 1.0}));
        /* The frame's own readback window covers the whole texture. */
        assertEquals((int) m_readback_byte_count, frame.getReadback().getByteCount());
    }
}
