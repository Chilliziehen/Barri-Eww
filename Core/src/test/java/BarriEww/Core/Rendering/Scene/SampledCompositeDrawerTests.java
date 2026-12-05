package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Interoperability.HostCompositeFrame;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * The sampled draw's stream must bind the pipeline before the descriptor set (the runtime binds
 * sets against the bound pipeline's layout), then set viewport and scissor and draw the full-screen
 * triangle. The drawer also refuses a pass that owns no single scope or fewer than two uses.
 */
class SampledCompositeDrawerTests {
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_float_layout =
            ValueLayout.JAVA_FLOAT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void commandStreamBindsPipelineThenBindingsThenViewportScissorAndDraw() {
        SampledCompositeDrawer drawer = new SampledCompositeDrawer(0, 0, 16, 12);

        byte[] streamBytes = drawer.buildCommandStream();
        MemorySegment stream = MemorySegment.ofArray(streamBytes);

        assertEquals(SampledCompositeDrawer.m_command_stream_byte_size, streamBytes.length);
        assertEquals(0x0001L, (long) (stream.get(m_short_layout, 0L) & 0xFFFF));
        assertEquals(16L, (long) stream.get(m_int_layout, 4L));
        assertEquals(0L, (long) stream.get(m_int_layout, 8L));
        assertEquals(0x0009L, (long) (stream.get(m_short_layout, 16L) & 0xFFFF));
        assertEquals(24L, (long) stream.get(m_int_layout, 20L));
        assertEquals(0L, (long) stream.get(m_int_layout, 24L));
        assertEquals(1L, (long) stream.get(m_int_layout, 28L));
        assertEquals(0L, (long) stream.get(m_int_layout, 32L));
        assertEquals(0L, (long) stream.get(m_int_layout, 36L));
        assertEquals(0x0006L, (long) (stream.get(m_short_layout, 40L) & 0xFFFF));
        assertEquals(32L, (long) stream.get(m_int_layout, 44L));
        assertEquals(16.0f, (float) stream.get(m_float_layout, 56L));
        assertEquals(12.0f, (float) stream.get(m_float_layout, 60L));
        assertEquals(1.0f, (float) stream.get(m_float_layout, 68L));
        assertEquals(0x0007L, (long) (stream.get(m_short_layout, 72L) & 0xFFFF));
        assertEquals(24L, (long) stream.get(m_int_layout, 76L));
        assertEquals(16L, (long) stream.get(m_int_layout, 88L));
        assertEquals(12L, (long) stream.get(m_int_layout, 92L));
        assertEquals(0x0010L, (long) (stream.get(m_short_layout, 96L) & 0xFFFF));
        assertEquals(24L, (long) stream.get(m_int_layout, 100L));
        assertEquals(3L, (long) stream.get(m_int_layout, 104L));
        assertEquals(1L, (long) stream.get(m_int_layout, 108L));
        assertEquals("DRAW", drawer.getOpcodeName());
        assertEquals(0, drawer.getPipelineSlotIndex());
        assertEquals(0, drawer.getBindingSlotIndex());
    }

    @Test
    void constructionRejectsUnusableDraws() {
        assertThrows(IllegalArgumentException.class, () -> new SampledCompositeDrawer(-1, 0, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new SampledCompositeDrawer(0, -1, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new SampledCompositeDrawer(0, 0, 0, 4));
        assertThrows(IllegalArgumentException.class, () -> new SampledCompositeDrawer(0, 0, 4, -1));
    }

    @Test
    void appendSampledTaskNeedsBothUsesAndThePassScope() throws Exception {
        HostCompositeFrame frame = prepareSampledFrame();
        SampledCompositeDrawer drawer = new SampledCompositeDrawer(0, 0, 8, 8);
        RenderTaskBuilder builder = new RenderTaskBuilder(frame.getFramePlan(),
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        long passIdentifier = frame.getFramePlan().getPasses().get(0).getPassIdentifier();
        long batchIdentifier = builder.beginSubmissionBatch(passIdentifier,
                frame.getFramePlan().getPasses().get(0).getStableOrderIndex(), List.of());

        long taskIdentifier = drawer.appendSampledTask(frame.getFramePlan(), passIdentifier,
                batchIdentifier, 0L, List.of(), builder);

        RenderTaskBatch batch = builder.finish();
        assertEquals(1, batch.getTasks().size());
        assertEquals(taskIdentifier, batch.getTasks().get(0).getTaskIdentifier());
        assertEquals(RenderTaskKind.GRAPHICS, batch.getTasks().get(0).getTaskKind());
        assertTrue(batch.getTasks().get(0).getRenderingScopeIdentifier() > 0L);
    }

    @Test
    void appendSampledTaskRefusesAPassWithoutUses() throws Exception {
        HostCompositeFrame frame = prepareSampledFrame();
        SampledCompositeDrawer drawer = new SampledCompositeDrawer(0, 0, 8, 8);
        RenderTaskBuilder builder = new RenderTaskBuilder(frame.getFramePlan(),
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        long passIdentifier = frame.getFramePlan().getPasses().get(0).getPassIdentifier();
        long batchIdentifier = builder.beginSubmissionBatch(passIdentifier,
                frame.getFramePlan().getPasses().get(0).getStableOrderIndex(), List.of());

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> drawer.appendSampledTask(frame.getFramePlan(), passIdentifier + 1000L,
                        batchIdentifier, 0L, List.of(), builder));
        assertTrue(failure.getMessage().contains("read and a write use"));
    }

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(7601L, 1L, 1L, 0L);

    private static HostCompositeFrame prepareSampledFrame() throws RenderingOperationException {
        DeviceCapabilities capabilities = new DeviceCapabilities(7L, 0, 0b111L, 16384, 8,
                1073741824L, 256L, 16L, true, true, true, false, false, false, Map.of(1,
                        new FormatCapabilities(1, 0b100000011L, 0b10, true, false),
                        2, new FormatCapabilities(2, 0b100000011L, 0b10, true, false)));
        return HostCompositeFrame.prepare(7601L, 1L, m_execution_identity,
                CommandStreamImageFormat.B8G8R8A8_UNORM, 8, 8, "swapchain.color", 9001L, 9002L,
                9301L, HostCompositeFrame.CompositeMode.SAMPLE,
                CommandStreamImageFormat.R8G8B8A8_UNORM, capabilities,
                RenderingLimits.createDevelopmentDefaults(), 1L);
    }
}
