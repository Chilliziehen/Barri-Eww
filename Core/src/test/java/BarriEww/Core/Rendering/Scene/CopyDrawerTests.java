package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.CommandStream.CommandStreamOpcode;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * The copy task's stream must be the bare command sequence the runtime parses. The reference
 * writer always prepends its lane header; were it sent, the runtime would read that header as a
 * command and reject the whole enqueue.
 */
class CopyDrawerTests {
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void commandStreamIsTheBareCopyImageCommand() {
        CopyDrawer drawer = new CopyDrawer(0, 1, 16, 12);

        byte[] streamBytes = drawer.buildCommandStream();
        MemorySegment stream = MemorySegment.ofArray(streamBytes);

        assertEquals(CopyDrawer.m_command_stream_byte_size, streamBytes.length);
        assertEquals(CommandStreamOpcode.COPY_IMAGE.rawOpcodeValue(),
                (long) (stream.get(m_short_layout, 0L) & 0xFFFF));
        /* The reserved word is what the runtime parser checks first; the header must not sit here. */
        assertEquals(0L, (long) stream.get(m_short_layout, 2L));
        assertEquals(64L, (long) stream.get(m_int_layout, 4L));
        assertEquals(0L, (long) stream.get(m_int_layout, 8L));
        assertEquals(1L, (long) stream.get(m_int_layout, 12L));
        assertEquals(16L, (long) stream.get(m_int_layout, 48L));
        assertEquals(12L, (long) stream.get(m_int_layout, 52L));
        assertEquals(CommandStreamOpcode.COPY_IMAGE.name(), drawer.getOpcodeName());
    }

    @Test
    void constructionRejectsUnusableCopies() {
        assertThrows(IllegalArgumentException.class, () -> new CopyDrawer(1, 1, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new CopyDrawer(-1, 1, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new CopyDrawer(0, 1, 0, 4));
        assertThrows(IllegalArgumentException.class, () -> new CopyDrawer(0, 1, 4, -1));
    }
}
