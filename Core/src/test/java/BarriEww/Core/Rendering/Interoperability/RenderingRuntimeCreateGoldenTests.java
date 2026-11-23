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

/** Cross-language golden test for the 0.2 create request fixture. */
class RenderingRuntimeCreateGoldenTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void committedCreateFixtureMatchesTheWriter() throws Exception {
        byte[] committedBytes = readFixture();
        byte[] generatedBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();

        assertArrayEquals(generatedBytes, committedBytes);
        MemorySegment envelope = MemorySegment.ofArray(committedBytes);
        assertEquals(0x54524542, envelope.get(m_integer_layout, 0L));
        assertEquals((short) 1, envelope.get(m_short_layout, 4L));
        assertEquals((short) 0, envelope.get(m_short_layout, 6L));
        assertEquals(96, envelope.get(m_integer_layout, 8L));
        assertEquals(1, envelope.get(m_integer_layout, 12L));
        assertEquals(committedBytes.length, envelope.get(m_long_layout, 16L));
        assertEquals(1L, envelope.get(m_long_layout, 24L));
        assertEquals(0L, envelope.get(m_long_layout, 32L));
        assertEquals(0L, envelope.get(m_long_layout, 40L));
        assertEquals(0L, envelope.get(m_long_layout, 48L));
        assertEquals(0L, envelope.get(m_long_layout, 56L));
        assertEquals(96L, envelope.get(m_long_layout, 64L));
        assertEquals(2, envelope.get(m_integer_layout, 72L));
        assertEquals(1, envelope.get(m_integer_layout, 96L));
        assertEquals(2, envelope.get(m_integer_layout, 128L));
        assertEquals(RenderingProtocolRecordLayout.m_runtime_create_stride,
                envelope.get(m_integer_layout, 100L));
        assertEquals(RenderingProtocolRecordLayout.m_runtime_limits_stride,
                envelope.get(m_integer_layout, 132L));
    }

    @Test
    void committedCreateFixtureCarriesEveryBootstrapFieldAtItsOffset() throws Exception {
        MemorySegment envelope = MemorySegment.ofArray(readFixture());
        long createOffset = sectionOffset(envelope, 1);
        assertEquals(1L, envelope.get(m_long_layout, createOffset));
        assertEquals(2L, envelope.get(m_long_layout, createOffset + 8L));
        assertEquals(3L, envelope.get(m_long_layout, createOffset + 16L));
        assertEquals(4L, envelope.get(m_long_layout, createOffset + 24L));
        assertEquals(5L, envelope.get(m_long_layout, createOffset + 32L));
        assertEquals(6L, envelope.get(m_long_layout, createOffset + 40L));
        assertEquals(7L, envelope.get(m_long_layout, createOffset + 48L));
        assertEquals(8L, envelope.get(m_long_layout, createOffset + 56L));
        assertEquals(9, envelope.get(m_integer_layout, createOffset + 64L));
        assertEquals(10, envelope.get(m_integer_layout, createOffset + 68L));
        assertEquals(4, envelope.get(m_integer_layout, createOffset + 72L));
        assertEquals(32, envelope.get(m_integer_layout, createOffset + 76L));
        assertEquals(3, envelope.get(m_integer_layout, createOffset + 80L));
        assertEquals(14, envelope.get(m_integer_layout, createOffset + 84L));
        assertEquals(256L, envelope.get(m_long_layout, createOffset + 88L));
        assertEquals(65536L, envelope.get(m_long_layout, createOffset + 96L));
        assertEquals(4096L, envelope.get(m_long_layout, createOffset + 104L));
        assertEquals(3L, envelope.get(m_long_layout, createOffset + 112L));
        assertEquals(1_000_000_000L, envelope.get(m_long_layout, createOffset + 120L));

        long limitsOffset = sectionOffset(envelope, 2);
        long[] expectedLimits = {64L, 4096L, 8192L, 8L, 256L, 65536L, 1_048_576L, 3L, 4L, 8L,
                6L, 536_870_912L};
        for (int limitIndex = 0; limitIndex < expectedLimits.length; limitIndex++) {
            assertEquals(expectedLimits[limitIndex],
                    envelope.get(m_long_layout, limitsOffset + 8L * limitIndex));
        }
        assertEquals(64L, envelope.get(m_long_layout, limitsOffset + 96L));
        assertEquals(1024L, envelope.get(m_long_layout, limitsOffset + 104L));
        assertEquals(128L, envelope.get(m_long_layout, limitsOffset + 112L));
        assertEquals(0L, envelope.get(m_long_layout, limitsOffset + 120L));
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
                "RuntimeCreateRequestVersionOne.bin");
        assertTrue(Files.isRegularFile(fixturePath), "Missing fixture: " + fixturePath);
        return Files.readAllBytes(fixturePath);
    }
}
