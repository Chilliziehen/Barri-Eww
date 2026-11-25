package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Checks the production create-request builder against the 0.2 envelope contract. */
class RenderingRuntimeRequestWriterTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static PresentationBootstrapHandles createHandles() {
        return new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);
    }

    private static Map<Integer, long[]> readDirectory(byte[] envelopeBytes) {
        MemorySegment envelope = MemorySegment.ofArray(envelopeBytes);
        assertEquals(RenderingRequestWriter.m_request_magic,
                envelope.get(m_integer_layout, 0L));
        int sectionCount = envelope.get(m_integer_layout, 72L);
        Map<Integer, long[]> directory = new LinkedHashMap<>();
        for (int entryIndex = 0; entryIndex < sectionCount; entryIndex++) {
            long entryOffset = RenderingRequestWriter.m_header_byte_size
                    + (long) entryIndex * RenderingRequestWriter.m_section_entry_byte_size;
            int sectionType = envelope.get(m_integer_layout, entryOffset);
            int stride = envelope.get(m_integer_layout, entryOffset + 4L);
            long elementCount = envelope.get(m_long_layout, entryOffset + 16L);
            long byteSize = envelope.get(m_long_layout, entryOffset + 24L);
            directory.put(sectionType, new long[] {stride, elementCount, byteSize});
        }
        return directory;
    }

    @Test
    void createRequestCarriesTheCreateAndLimitSections() throws Exception {
        byte[] request = RenderingRuntimeRequestWriter.buildCreateRequest(createHandles(),
                RenderingLimits.createDevelopmentDefaults());

        MemorySegment envelope = MemorySegment.ofArray(request);
        assertEquals(RenderingRuntimeRequestWriter.m_operation_create,
                envelope.get(m_integer_layout, 12L));
        Map<Integer, long[]> directory = readDirectory(request);
        assertEquals(2, directory.size());
        assertEquals(RenderingProtocolRecordLayout.m_runtime_create_stride,
                directory.get(RenderingProtocolSection.m_runtime_create)[0]);
        assertEquals(1L, directory.get(RenderingProtocolSection.m_runtime_create)[1]);
        assertEquals(RenderingProtocolRecordLayout.m_runtime_limits_stride,
                directory.get(RenderingProtocolSection.m_runtime_limits)[0]);
        assertEquals(1L, directory.get(RenderingProtocolSection.m_runtime_limits)[1]);
    }

    @Test
    void createRequestCopiesTheBorrowedHandles() throws Exception {
        PresentationBootstrapHandles handles = createHandles();
        byte[] request = RenderingRuntimeRequestWriter.buildCreateRequest(handles,
                RenderingLimits.createDevelopmentDefaults(), 7L, 9L,
                RenderingRuntimeRequestWriter.m_default_capability_mask);

        Map<Integer, long[]> directory = readDirectory(request);
        long createOffset = directory.get(RenderingProtocolSection.m_runtime_create)[2];
        long sectionStart = findSectionStart(request, RenderingProtocolSection.m_runtime_create);
        MemorySegment envelope = MemorySegment.ofArray(request);
        assertEquals(handles.instanceHandle(),
                envelope.get(m_long_layout, sectionStart
                        + RenderingProtocolRecordLayout.m_runtime_create_instance_handle_offset));
        assertEquals(handles.logicalDeviceHandle(),
                envelope.get(m_long_layout, sectionStart
                        + RenderingProtocolRecordLayout.m_runtime_create_logical_device_offset));
        assertEquals(handles.graphicsQueueHandle(),
                envelope.get(m_long_layout, sectionStart
                        + RenderingProtocolRecordLayout.m_runtime_create_graphics_queue_offset));
        assertTrue(createOffset > 0L);
    }

    private static long findSectionStart(byte[] envelopeBytes, int sectionType) {
        MemorySegment envelope = MemorySegment.ofArray(envelopeBytes);
        int sectionCount = envelope.get(m_integer_layout, 72L);
        for (int entryIndex = 0; entryIndex < sectionCount; entryIndex++) {
            long entryOffset = RenderingRequestWriter.m_header_byte_size
                    + (long) entryIndex * RenderingRequestWriter.m_section_entry_byte_size;
            if (envelope.get(m_integer_layout, entryOffset) == sectionType) {
                return envelope.get(m_long_layout, entryOffset + 8L);
            }
        }
        throw new IllegalArgumentException("missing section " + sectionType);
    }

    @Test
    void createRequestRejectsMissingHandlesAndGenerations() {
        PresentationBootstrapHandles noInstance = new PresentationBootstrapHandles(0L, 22L, 33L,
                44L, 55L, 55L, 0, 0);
        assertThrows(IllegalArgumentException.class,
                () -> RenderingRuntimeRequestWriter.buildCreateRequest(noInstance,
                        RenderingLimits.createDevelopmentDefaults()));
        assertThrows(IllegalArgumentException.class,
                () -> RenderingRuntimeRequestWriter.buildCreateRequest(createHandles(),
                        RenderingLimits.createDevelopmentDefaults(), 0L, 1L,
                        RenderingRuntimeRequestWriter.m_default_capability_mask));
        assertThrows(NullPointerException.class,
                () -> RenderingRuntimeRequestWriter.buildCreateRequest(null,
                        RenderingLimits.createDevelopmentDefaults()));
    }
}
