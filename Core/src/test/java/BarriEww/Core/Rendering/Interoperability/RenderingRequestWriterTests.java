package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/** Unit tests for the 0.2 request envelope writer. */
class RenderingRequestWriterTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void envelopeCarriesHeaderIdentityAndOrderedDirectory() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(512L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 4);
            writer.writeHeader(7, 3L, new ExecutionIdentity(11L, 12L, 13L, 14L), 0L);
            MemorySegment firstSection =
                    writer.beginSection(RenderingProtocolSection.m_data_bytes, 1, 5L);
            firstSection.set(ValueLayout.JAVA_BYTE, 0L, (byte) 0x7f);
            MemorySegment identifiersSection =
                    writer.beginSection(RenderingProtocolSection.m_identifiers, 8, 2L);
            identifiersSection.set(m_long_layout, 0L, 21L);
            identifiersSection.set(m_long_layout, 8L, 22L);
            MemorySegment envelope = writer.finish();

            assertEquals(0x54524542, envelope.get(m_integer_layout, 0L));
            assertEquals(RenderingRequestWriter.m_header_byte_size,
                    envelope.get(m_integer_layout, 8L));
            assertEquals(7, envelope.get(m_integer_layout, 12L));
            assertEquals(3L, envelope.get(m_long_layout, 24L));
            assertEquals(11L, envelope.get(m_long_layout, 32L));
            assertEquals(12L, envelope.get(m_long_layout, 40L));
            assertEquals(13L, envelope.get(m_long_layout, 48L));
            assertEquals(14L, envelope.get(m_long_layout, 56L));
            assertEquals(RenderingRequestWriter.m_header_byte_size,
                    envelope.get(m_long_layout, 64L));
            assertEquals(2, envelope.get(m_integer_layout, 72L));
            assertEquals(envelope.byteSize(), envelope.get(m_long_layout, 16L));
            assertEquals(0L, envelope.byteSize() % 8L);

            assertEquals(RenderingProtocolSection.m_identifiers,
                    envelope.get(m_integer_layout, 96L));
            assertEquals(RenderingProtocolSection.m_data_bytes,
                    envelope.get(m_integer_layout, 128L));
            assertEquals(8, envelope.get(m_integer_layout, 100L));
            assertEquals(2L, envelope.get(m_long_layout, 112L));
            assertEquals(16L, envelope.get(m_long_layout, 120L));
            long dataSectionOffset = envelope.get(m_long_layout, 136L);
            assertEquals(0x7f, envelope.get(ValueLayout.JAVA_BYTE, dataSectionOffset));
            assertThrows(IllegalArgumentException.class,
                    () -> envelope.set(ValueLayout.JAVA_BYTE, 0L, (byte) 1));
        }
    }

    @Test
    void writerRejectsDuplicatesUnknownSectionsAndOverflow() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(512L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 4);
            assertThrows(RenderingOperationException.class,
                    () -> writer.beginSection(RenderingProtocolSection.m_identifiers, 8, 1L));
            writer.writeHeader(7, 1L, null, 0L);
            assertThrows(RenderingOperationException.class,
                    () -> writer.writeHeader(8, 2L, null, 0L));
            assertThrows(RenderingOperationException.class,
                    () -> writer.beginSection(9999, 4, 1L));
            writer.beginSection(RenderingProtocolSection.m_identifiers, 8, 1L);
            assertThrows(RenderingOperationException.class,
                    () -> writer.beginSection(RenderingProtocolSection.m_identifiers, 8, 1L));
            RenderingOperationException capacityFailure = assertThrows(
                    RenderingOperationException.class, () -> writer.beginSection(
                            RenderingProtocolSection.m_data_bytes, 1, 1024L));
            assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                    capacityFailure.getFailure().getErrorCode());
            RenderingOperationException overflowFailure = assertThrows(
                    RenderingOperationException.class, () -> writer.beginSection(
                            RenderingProtocolSection.m_shader_blobs, Integer.MAX_VALUE,
                            Long.MAX_VALUE));
            assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                    overflowFailure.getFailure().getErrorCode());
            writer.finish();
            assertThrows(RenderingOperationException.class, writer::finish);
        }
    }

    @Test
    void writerRejectsTinyTargetAndMarksIdentityZeroForStatelessRequests() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            assertThrows(IllegalArgumentException.class,
                    () -> new RenderingRequestWriter(arena.allocate(64L, 8L), 2));
            MemorySegment target = arena.allocate(256L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 4);
            writer.writeHeader(1, 1L, null, 9L);
            MemorySegment envelope = writer.finish();
            assertEquals(0L, envelope.get(m_long_layout, 32L));
            assertEquals(0L, envelope.get(m_long_layout, 40L));
            assertEquals(0L, envelope.get(m_long_layout, 48L));
            assertEquals(0L, envelope.get(m_long_layout, 56L));
            assertEquals(9L, envelope.get(m_long_layout, 80L));
            assertEquals(0, envelope.get(m_integer_layout, 72L));
            assertTrue(RenderingProtocolSection.isRegistered(RenderingProtocolSection.m_pipelines));
        }
    }
}
