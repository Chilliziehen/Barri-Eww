package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Cross-language golden test for the 0.2 enqueue request fixture. */
class RenderingFrameEnqueueGoldenTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void committedEnqueueFixtureMatchesTheWriter() throws Exception {
        byte[] committedBytes = readFixture();
        byte[] generatedBytes = RenderingProtocolGoldenGenerator.buildFrameEnqueueRequest();

        assertArrayEquals(generatedBytes, committedBytes);
        MemorySegment envelope = MemorySegment.ofArray(committedBytes);
        assertEquals(0x54524542, envelope.get(m_integer_layout, 0L));
        assertEquals(3, envelope.get(m_integer_layout, 12L));
        assertEquals(committedBytes.length, envelope.get(m_long_layout, 16L));
        assertEquals(3L, envelope.get(m_long_layout, 24L));
        assertEquals(9, envelope.get(m_integer_layout, 72L));
    }

    @Test
    void committedEnqueueFixtureCarriesEveryTaskFieldAtItsOffset() throws Exception {
        MemorySegment envelope = MemorySegment.ofArray(readFixture());
        long taskOffset = sectionOffset(envelope, 40);
        assertEquals(1000L, envelope.get(m_long_layout, taskOffset));
        assertEquals(7L, envelope.get(m_long_layout, taskOffset + 8L));
        assertEquals(200L, envelope.get(m_long_layout, taskOffset + 16L));
        assertEquals(5L, envelope.get(m_long_layout, taskOffset + 24L));
        assertEquals(8L, envelope.get(m_long_layout, taskOffset + 32L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 40L));
        assertEquals(RenderingProtocolCode.m_task_kind_graphics,
                envelope.get(m_integer_layout, taskOffset + 44L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 48L));
        assertEquals(2, envelope.get(m_integer_layout, taskOffset + 52L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 56L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 60L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 64L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 68L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 72L));
        assertEquals(0L, envelope.get(m_long_layout, taskOffset + 76L));
        assertEquals(0L, envelope.get(m_long_layout, taskOffset + 84L));
        assertEquals(0, envelope.get(m_integer_layout, taskOffset + 92L));

        long batchOffset = sectionOffset(envelope, 41);
        assertEquals(200L, envelope.get(m_long_layout, batchOffset));
        assertEquals(7L, envelope.get(m_long_layout, batchOffset + 8L));
        assertEquals(1, envelope.get(m_integer_layout, batchOffset + 24L));
        assertEquals(2, envelope.get(m_integer_layout, batchOffset + 40L));
        assertEquals(0L, envelope.get(m_long_layout, batchOffset + 48L));
        assertEquals(0L, envelope.get(m_long_layout, batchOffset + 56L));

        long dependencyOffset = sectionOffset(envelope, 42);
        assertEquals(900L, envelope.get(m_long_layout, dependencyOffset));
        assertEquals(200L, envelope.get(m_long_layout, dependencyOffset + 8L));
        assertEquals(200L, envelope.get(m_long_layout, dependencyOffset + 16L));

        long useIndexOffset = sectionOffset(envelope, 43);
        assertEquals(0, envelope.get(m_integer_layout, useIndexOffset));
        assertEquals(1, envelope.get(m_integer_layout, useIndexOffset + 4L));

        long streamOffset = sectionOffset(envelope, 44);
        assertEquals(0L, envelope.get(m_long_layout, streamOffset));
        assertEquals(8L, envelope.get(m_long_layout, streamOffset + 8L));

        long commandByteOffset = sectionOffset(envelope, 45);
        for (long byteIndex = 0L; byteIndex < 8L; byteIndex++) {
            assertEquals(0x11,
                    envelope.get(ValueLayout.JAVA_BYTE, commandByteOffset + byteIndex));
        }

        long resourceSlotOffset = sectionOffset(envelope, 46);
        assertEquals(5L, envelope.get(m_long_layout, resourceSlotOffset));
        assertEquals(RenderingProtocolCode.m_range_kind_image_subresources,
                envelope.get(m_integer_layout, resourceSlotOffset + 32L));
        assertEquals(1, envelope.get(m_integer_layout, resourceSlotOffset + 72L));
        assertEquals(RenderingProtocolCode.m_view_kind_image_two_dimensional,
                envelope.get(m_integer_layout, resourceSlotOffset + 76L));
        assertEquals(300L, envelope.get(m_long_layout, resourceSlotOffset + 80L));

        long bindingSlotOffset = sectionOffset(envelope, 47);
        assertEquals(400L, envelope.get(m_long_layout, bindingSlotOffset));
        assertEquals(401L, envelope.get(m_long_layout, bindingSlotOffset + 8L));
        long pipelineSlotOffset = sectionOffset(envelope, 48);
        assertEquals(500L, envelope.get(m_long_layout, pipelineSlotOffset));
        assertEquals(501L, envelope.get(m_long_layout, pipelineSlotOffset + 8L));
    }

    private static long sectionOffset(MemorySegment envelope, int sectionType) {
        int sectionCount = envelope.get(m_integer_layout, 72L);
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            long entryOffset = 96L + 32L * sectionIndex;
            if (envelope.get(m_integer_layout, entryOffset) == sectionType) {
                return envelope.get(m_long_layout, entryOffset + 8L);
            }
        }
        throw new AssertionError("Missing section " + sectionType);
    }

    private static byte[] readFixture() throws Exception {
        String testDataDirectory = System.getProperty("barrieww.testDataDirectory");
        Path fixturePath = Path.of(testDataDirectory, "RenderingProtocol",
                "FrameEnqueueRequestVersionOne.bin");
        assertTrue(Files.isRegularFile(fixturePath), "Missing fixture: " + fixturePath);
        return Files.readAllBytes(fixturePath);
    }
}
