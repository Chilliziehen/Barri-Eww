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

/** Cross-language golden test for the 0.2 realize request fixture. */
class RenderingProtocolGoldenTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_float_layout =
            ValueLayout.JAVA_FLOAT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void committedRealizationFixtureMatchesTheWriter() throws Exception {
        byte[] committedBytes = readFixture();
        byte[] generatedBytes = RenderingProtocolGoldenGenerator.buildFrameRealizationRequest();

        assertArrayEquals(generatedBytes, committedBytes);
        MemorySegment envelope = MemorySegment.ofArray(committedBytes);
        assertEquals(0x54524542, envelope.get(m_integer_layout, 0L));
        assertEquals((short) 1, envelope.get(m_short_layout, 4L));
        assertEquals((short) 0, envelope.get(m_short_layout, 6L));
        assertEquals(96, envelope.get(m_integer_layout, 8L));
        assertEquals(2, envelope.get(m_integer_layout, 12L));
        assertEquals(committedBytes.length, envelope.get(m_long_layout, 16L));
        assertEquals(1L, envelope.get(m_long_layout, 24L));
        assertEquals(11L, envelope.get(m_long_layout, 32L));
        assertEquals(12L, envelope.get(m_long_layout, 40L));
        assertEquals(13L, envelope.get(m_long_layout, 48L));
        assertEquals(14L, envelope.get(m_long_layout, 56L));
        assertEquals(96L, envelope.get(m_long_layout, 64L));
        assertEquals(13, envelope.get(m_integer_layout, 72L));
        assertEquals(0, envelope.get(m_integer_layout, 76L));
        assertEquals(0L, envelope.get(m_long_layout, 80L));
        assertEquals(0L, envelope.get(m_long_layout, 88L));
    }

    @Test
    void committedRealizationFixtureCarriesEveryPlanFieldAtItsOffset() throws Exception {
        MemorySegment envelope = MemorySegment.ofArray(readFixture());
        assertEquals(10, envelope.get(m_integer_layout, 96L));
        assertEquals(11, envelope.get(m_integer_layout, 128L));
        assertEquals(13, envelope.get(m_integer_layout, 160L));
        assertEquals(14, envelope.get(m_integer_layout, 192L));
        assertEquals(16, envelope.get(m_integer_layout, 224L));
        assertEquals(17, envelope.get(m_integer_layout, 256L));
        assertEquals(20, envelope.get(m_integer_layout, 288L));
        assertEquals(21, envelope.get(m_integer_layout, 320L));
        assertEquals(22, envelope.get(m_integer_layout, 352L));
        assertEquals(23, envelope.get(m_integer_layout, 384L));
        assertEquals(24, envelope.get(m_integer_layout, 416L));
        assertEquals(25, envelope.get(m_integer_layout, 448L));
        assertEquals(33, envelope.get(m_integer_layout, 480L));

        long passOffset = sectionOffset(envelope, 10);
        assertEquals(64, envelope.get(m_integer_layout, 100L));
        assertEquals(7L, envelope.get(m_long_layout, passOffset));
        assertEquals(1, envelope.get(m_integer_layout, passOffset + 8L));
        assertEquals(2, envelope.get(m_integer_layout, passOffset + 12L));
        assertEquals(0, envelope.get(m_integer_layout, passOffset + 16L));
        assertEquals(0, envelope.get(m_integer_layout, passOffset + 20L));
        assertEquals(0, envelope.get(m_integer_layout, passOffset + 24L));
        assertEquals(1, envelope.get(m_integer_layout, passOffset + 28L));
        assertEquals(3, envelope.get(m_integer_layout, passOffset + 48L));
        assertEquals(1, envelope.get(m_integer_layout, passOffset + 52L));
        assertEquals(0L, envelope.get(m_long_layout, passOffset + 56L));

        long useOffset = sectionOffset(envelope, 11);
        assertEquals(3, envelope.get(m_integer_layout, useOffset + 80L));
        assertEquals(2, envelope.get(m_integer_layout, useOffset + 84L));
        assertEquals(1, envelope.get(m_integer_layout, useOffset + 88L));
        assertEquals(1, envelope.get(m_integer_layout, useOffset + 92L));
        assertEquals(1L | 512L, envelope.get(m_long_layout, useOffset + 96L));
        assertEquals(2L, envelope.get(m_long_layout, useOffset + 104L));

        long outputOffset = sectionOffset(envelope, 13);
        assertEquals(0L, envelope.get(m_long_layout, outputOffset + 72L));
        assertEquals(5, envelope.get(m_integer_layout, outputOffset + 80L));
        assertEquals(3, envelope.get(m_integer_layout, outputOffset + 84L));
        assertEquals(8192, envelope.get(m_integer_layout, outputOffset + 88L));

        long lifetimeOffset = sectionOffset(envelope, 14);
        assertEquals(0, envelope.get(m_integer_layout, lifetimeOffset + 32L));
        assertEquals(3, envelope.get(m_integer_layout, lifetimeOffset + 36L));
        assertEquals(2L, envelope.get(m_long_layout, lifetimeOffset + 40L));
        assertEquals(0, envelope.get(m_integer_layout, lifetimeOffset + 48L));

        long attachmentOffset = sectionOffset(envelope, 16);
        assertEquals(7L, envelope.get(m_long_layout, attachmentOffset));
        assertEquals(5L, envelope.get(m_long_layout, attachmentOffset + 8L));
        assertEquals(1, envelope.get(m_integer_layout, attachmentOffset + 20L));
        assertEquals(0, envelope.get(m_integer_layout, attachmentOffset + 80L));
        assertEquals(2, envelope.get(m_integer_layout, attachmentOffset + 84L));
        assertEquals(1, envelope.get(m_integer_layout, attachmentOffset + 88L));
        assertEquals(1, envelope.get(m_integer_layout, attachmentOffset + 92L));
        assertEquals(0.1f, envelope.get(m_float_layout, attachmentOffset + 96L));
        assertEquals(0.2f, envelope.get(m_float_layout, attachmentOffset + 100L));
        assertEquals(0.3f, envelope.get(m_float_layout, attachmentOffset + 104L));
        assertEquals(1.0f, envelope.get(m_float_layout, attachmentOffset + 108L));
        assertEquals(8L, envelope.get(m_long_layout, attachmentOffset + 112L));

        long scopeOffset = sectionOffset(envelope, 17);
        assertEquals(7L, envelope.get(m_long_layout, scopeOffset));
        assertEquals(8L, envelope.get(m_long_layout, scopeOffset + 8L));
        assertEquals(320, envelope.get(m_integer_layout, scopeOffset + 24L));
        assertEquals(240, envelope.get(m_integer_layout, scopeOffset + 28L));
        assertEquals(1, envelope.get(m_integer_layout, scopeOffset + 36L));

        long dataOffset = sectionOffset(envelope, 33);
        assertEquals(1, envelope.get(m_integer_layout, 484L));
        assertEquals(24L, envelope.get(m_long_layout, 504L));
        byte[] expectedName = {'c', 'o', 'l', 'o', 'r'};
        for (int byteIndex = 0; byteIndex < expectedName.length; byteIndex++) {
            assertEquals(expectedName[byteIndex],
                    envelope.get(ValueLayout.JAVA_BYTE, dataOffset + byteIndex));
        }
    }

    @Test
    void committedRealizationFixtureCarriesEveryResourceFieldAtItsOffset() throws Exception {
        MemorySegment envelope = MemorySegment.ofArray(readFixture());
        long requestOffset = sectionOffset(envelope, 20);
        assertEquals(2L, envelope.get(m_long_layout, requestOffset + 32L));
        assertEquals(3L, envelope.get(m_long_layout, requestOffset + 40L));
        assertEquals(RenderingProtocolCode.m_description_kind_image,
                envelope.get(m_integer_layout, requestOffset + 48L));
        assertEquals(2, envelope.get(m_integer_layout, requestOffset + 52L));
        assertEquals(0L, envelope.get(m_long_layout, requestOffset + 56L));
        assertEquals(0, envelope.get(m_integer_layout, requestOffset + 64L));
        assertEquals(1, envelope.get(m_integer_layout, requestOffset + 68L));
        assertEquals(1, envelope.get(m_integer_layout, requestOffset + 76L));
        long bufferRequestOffset = requestOffset + 96L;
        assertEquals(6L, envelope.get(m_long_layout, bufferRequestOffset));
        assertEquals(2, envelope.get(m_integer_layout, bufferRequestOffset + 48L));
        assertEquals(3, envelope.get(m_integer_layout, bufferRequestOffset + 52L));
        assertEquals(1, envelope.get(m_integer_layout, bufferRequestOffset + 64L));
        assertEquals(1, envelope.get(m_integer_layout, bufferRequestOffset + 68L));
        assertEquals(0, envelope.get(m_integer_layout, bufferRequestOffset + 76L));

        long imageDescriptionOffset = sectionOffset(envelope, 21);
        assertEquals(1, envelope.get(m_integer_layout, imageDescriptionOffset));
        assertEquals(320, envelope.get(m_integer_layout, imageDescriptionOffset + 4L));
        assertEquals(240, envelope.get(m_integer_layout, imageDescriptionOffset + 8L));
        assertEquals(RenderingProtocolCode.m_image_dimension_two_dimensional,
                envelope.get(m_integer_layout, imageDescriptionOffset + 28L));
        assertEquals(RenderingProtocolCode.m_usage_sampled
                        | RenderingProtocolCode.m_usage_color_attachment,
                envelope.get(m_long_layout, imageDescriptionOffset + 32L));

        long bufferDescriptionOffset = sectionOffset(envelope, 22);
        assertEquals(4096L, envelope.get(m_long_layout, bufferDescriptionOffset));
        assertEquals(256L, envelope.get(m_long_layout, bufferDescriptionOffset + 8L));
        assertEquals(RenderingProtocolCode.m_usage_transfer_destination,
                envelope.get(m_long_layout, bufferDescriptionOffset + 16L));
        assertEquals(2, envelope.get(m_integer_layout, bufferDescriptionOffset + 24L));

        long rangeOffset = sectionOffset(envelope, 23);
        assertEquals(RenderingProtocolCode.m_range_kind_image_subresources,
                envelope.get(m_integer_layout, rangeOffset));
        assertEquals(RenderingProtocolCode.m_range_kind_buffer_bytes,
                envelope.get(m_integer_layout, rangeOffset + 40L));
        assertEquals(16L, envelope.get(m_long_layout, rangeOffset + 72L));

        long tokenOffset = sectionOffset(envelope, 24);
        assertEquals(2L, envelope.get(m_long_layout, tokenOffset));
        assertEquals(7, envelope.get(m_integer_layout, tokenOffset + 8L));
        assertEquals(11L, envelope.get(m_long_layout, tokenOffset + 16L));

        long uploadOffset = sectionOffset(envelope, 25);
        assertEquals(6L, envelope.get(m_long_layout, uploadOffset));
        assertEquals(RenderingProtocolCode.m_range_kind_buffer_bytes,
                envelope.get(m_integer_layout, uploadOffset + 32L));
        assertEquals(16L, envelope.get(m_long_layout, uploadOffset + 64L));
        assertEquals(RenderingProtocolCode.m_upload_kind_host_write,
                envelope.get(m_integer_layout, uploadOffset + 72L));
        assertEquals(8L, envelope.get(m_long_layout, uploadOffset + 80L));
        assertEquals(16L, envelope.get(m_long_layout, uploadOffset + 88L));
        assertEquals(7L, envelope.get(m_long_layout, uploadOffset + 112L));
        assertEquals(1L, envelope.get(m_long_layout, uploadOffset + 120L));

        long dataOffset = sectionOffset(envelope, 33);
        byte[] expectedName = {'c', 'o', 'l', 'o', 'r'};
        for (int byteIndex = 0; byteIndex < expectedName.length; byteIndex++) {
            assertEquals(expectedName[byteIndex],
                    envelope.get(ValueLayout.JAVA_BYTE, dataOffset + byteIndex));
        }
        for (long byteOffset = 8L; byteOffset < 24L; byteOffset++) {
            assertEquals(0x5A, envelope.get(ValueLayout.JAVA_BYTE, dataOffset + byteOffset));
        }
    }

    private static long sectionOffset(MemorySegment envelope, int sectionType) {
        int sectionCount = envelope.get(m_integer_layout, 72L);
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            long entryOffset = 96L + 32L * sectionIndex;
            if (envelope.get(m_integer_layout, entryOffset) == sectionType) {
                long byteOffset = envelope.get(m_long_layout, entryOffset + 8L);
                assertTrue(byteOffset % 8L == 0L, "sections must stay eight-byte aligned");
                return byteOffset;
            }
        }
        throw new AssertionError("Missing section " + sectionType);
    }

    private static byte[] readFixture() throws Exception {
        String testDataDirectory = System.getProperty("barrieww.testDataDirectory");
        Path fixturePath = Path.of(testDataDirectory, "RenderingProtocol",
                "FrameRealizationRequestVersionOne.bin");
        assertTrue(Files.isRegularFile(fixturePath), "Missing fixture: " + fixturePath);
        return Files.readAllBytes(fixturePath);
    }
}
