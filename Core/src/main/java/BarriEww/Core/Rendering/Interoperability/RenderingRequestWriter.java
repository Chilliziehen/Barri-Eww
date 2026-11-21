package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One writer belongs to one synchronous call on the owner thread; it borrows the
 * target segment and keeps no resource references afterwards.
 * Encodes the 0.2 rendering request envelope: header, ordered section directory and section bytes.
 * The writer never grows the target silently and rejects unregistered or duplicate sections.
 */
public final class RenderingRequestWriter {
    /** Request magic "BERT". */
    public static final int m_request_magic = 0x54524542;
    public static final int m_request_major_version = 1;
    public static final int m_request_minor_version = 0;
    public static final int m_header_byte_size = 96;
    public static final int m_section_entry_byte_size = 32;
    public static final long m_no_frame_table_token = 0L;

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfShort m_short_layout =
            ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);

    private final MemorySegment m_target;
    private final int m_maximum_section_count;
    private final List<SectionHeader> m_sections = new ArrayList<>();
    private long m_write_offset;
    private int m_operation_code;
    private long m_request_sequence;
    private long m_frame_table_token;
    private ExecutionIdentity m_execution_identity;
    private boolean m_is_header_written;
    private boolean m_is_finished;

    /**
     * @param MemorySegment target Borrowed writable target; capacity must hold header, directory and
     *        every section
     * @param int maximumSectionCount Directory entries reserved up front; positive
     * @throws IllegalArgumentException When the capacity cannot hold the header and reserved
     *         directory, or the section count is not positive
     */
    public RenderingRequestWriter(MemorySegment target, int maximumSectionCount) {
        Objects.requireNonNull(target, "target");
        if (maximumSectionCount <= 0) {
            throw new IllegalArgumentException(
                    "maximumSectionCount must be positive: " + maximumSectionCount);
        }
        long directoryEnd = m_header_byte_size
                + (long) maximumSectionCount * m_section_entry_byte_size;
        if (target.byteSize() < directoryEnd) {
            throw new IllegalArgumentException(
                    "Target cannot hold the header and reserved section directory: "
                            + target.byteSize());
        }
        m_target = target;
        m_maximum_section_count = maximumSectionCount;
        m_write_offset = directoryEnd;
    }

    /**
     * @param int operationCode Registered operation code; positive
     * @param long requestSequence Request sequence; positive
     * @param ExecutionIdentity executionIdentity Execution identity, or null for requests without
     *        one (all four fields are written as zero)
     * @param long frameTableToken Frame table token, or zero when not needed
     * @throws RenderingOperationException When the header was already written or a value is invalid
     */
    public void writeHeader(int operationCode, long requestSequence,
                            ExecutionIdentity executionIdentity, long frameTableToken)
            throws RenderingOperationException {
        requireOpen();
        if (m_is_header_written) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeHeader",
                    "header was already written");
        }
        if (operationCode <= 0 || requestSequence <= 0L || frameTableToken < 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeHeader",
                    "operation code and request sequence must be positive");
        }
        m_operation_code = operationCode;
        m_request_sequence = requestSequence;
        m_frame_table_token = frameTableToken;
        m_execution_identity = executionIdentity;
        m_is_header_written = true;
    }

    /**
     * @param int sectionType Registered section code
     * @param int stride Element stride in bytes; positive
     * @param long elementCount Element count; non-negative
     * @return MemorySegment Writable slice for exactly stride times count bytes
     * @throws RenderingOperationException When the section is unregistered, duplicated, or exceeds
     *         the target capacity
     */
    public MemorySegment beginSection(int sectionType, int stride, long elementCount)
            throws RenderingOperationException {
        requireOpen();
        if (!m_is_header_written) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "beginSection",
                    "header must be written before sections");
        }
        if (!RenderingProtocolSection.isRegistered(sectionType)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "beginSection",
                    "unknown section type " + sectionType);
        }
        if (m_sections.size() >= m_maximum_section_count) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "beginSection",
                    "reserved section directory is full");
        }
        for (SectionHeader existingSection : m_sections) {
            if (existingSection.m_type == sectionType) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, "beginSection",
                        "duplicate section type " + sectionType);
            }
        }
        if (stride <= 0 || elementCount < 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "beginSection",
                    "stride must be positive and element count non-negative");
        }
        long byteSize;
        try {
            byteSize = Math.multiplyExact((long) stride, elementCount);
        } catch (ArithmeticException overflow) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "beginSection",
                    "section byte size overflows");
        }
        long sectionOffset;
        try {
            sectionOffset = alignToEight(m_write_offset);
        } catch (ArithmeticException overflow) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "beginSection",
                    "section offset overflows");
        }
        long sectionEnd = sectionOffset + byteSize;
        if (sectionEnd < sectionOffset || sectionEnd > m_target.byteSize()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "beginSection",
                    "section does not fit the target capacity");
        }
        m_sections.add(new SectionHeader(sectionType, stride, sectionOffset, elementCount,
                byteSize));
        m_write_offset = sectionEnd;
        return m_target.asSlice(sectionOffset, byteSize);
    }

    /**
     * @return MemorySegment Read-only envelope slice from offset zero to the padded total size
     * @throws RenderingOperationException When the header was not written or the directory layout is
     *         invalid
     */
    public MemorySegment finish() throws RenderingOperationException {
        requireOpen();
        if (!m_is_header_written) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "finish",
                    "header was not written");
        }
        List<SectionHeader> sortedSections = new ArrayList<>(m_sections);
        sortedSections.sort(java.util.Comparator.comparingInt(section -> section.m_type));
        long directoryByteSize = (long) sortedSections.size() * m_section_entry_byte_size;
        long directoryEnd = m_header_byte_size + directoryByteSize;
        long totalByteSize = alignToEight(m_write_offset);
        if (directoryEnd > m_target.byteSize() || totalByteSize > m_target.byteSize()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "finish",
                    "envelope does not fit the target capacity");
        }
        long firstSectionOffset = totalByteSize;
        for (SectionHeader section : sortedSections) {
            firstSectionOffset = Math.min(firstSectionOffset, section.m_byte_offset);
        }
        if (directoryEnd > firstSectionOffset) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "finish",
                    "section directory overlaps section bytes");
        }
        writeHeaderBytes(totalByteSize, sortedSections.size());
        long directoryOffset = m_header_byte_size;
        for (SectionHeader section : sortedSections) {
            m_target.set(m_integer_layout, directoryOffset, section.m_type);
            m_target.set(m_integer_layout, directoryOffset + 4L, section.m_stride);
            m_target.set(m_long_layout, directoryOffset + 8L, section.m_byte_offset);
            m_target.set(m_long_layout, directoryOffset + 16L, section.m_element_count);
            m_target.set(m_long_layout, directoryOffset + 24L, section.m_byte_size);
            directoryOffset += m_section_entry_byte_size;
        }
        zeroFill(directoryEnd, firstSectionOffset);
        zeroFill(m_write_offset, totalByteSize);
        m_is_finished = true;
        return m_target.asSlice(0L, totalByteSize).asReadOnly();
    }

    private void writeHeaderBytes(long totalByteSize, int sectionCount) {
        m_target.set(m_integer_layout, 0L, m_request_magic);
        m_target.set(m_short_layout, 4L, (short) m_request_major_version);
        m_target.set(m_short_layout, 6L, (short) m_request_minor_version);
        m_target.set(m_integer_layout, 8L, m_header_byte_size);
        m_target.set(m_integer_layout, 12L, m_operation_code);
        m_target.set(m_long_layout, 16L, totalByteSize);
        m_target.set(m_long_layout, 24L, m_request_sequence);
        if (m_execution_identity == null) {
            m_target.set(m_long_layout, 32L, 0L);
            m_target.set(m_long_layout, 40L, 0L);
            m_target.set(m_long_layout, 48L, 0L);
            m_target.set(m_long_layout, 56L, 0L);
        } else {
            m_target.set(m_long_layout, 32L, m_execution_identity.getGraphIdentifier());
            m_target.set(m_long_layout, 40L, m_execution_identity.getDefinitionRevision());
            m_target.set(m_long_layout, 48L, m_execution_identity.getExecutionSequence());
            m_target.set(m_long_layout, 56L, m_execution_identity.getViewIdentifier());
        }
        m_target.set(m_long_layout, 64L, m_header_byte_size);
        m_target.set(m_integer_layout, 72L, sectionCount);
        m_target.set(m_integer_layout, 76L, 0);
        m_target.set(m_long_layout, 80L, m_frame_table_token);
        m_target.set(m_long_layout, 88L, 0L);
    }

    private void zeroFill(long startOffset, long endOffset) {
        for (long offset = startOffset; offset < endOffset; offset++) {
            m_target.set(ValueLayout.JAVA_BYTE, offset, (byte) 0);
        }
    }

    private long alignToEight(long byteOffset) {
        return (byteOffset + 7L) & ~7L;
    }

    private void requireOpen() throws RenderingOperationException {
        if (m_is_finished) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writer",
                    "writer is already finished");
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode, null, 0L, null,
                operationName, detail, null));
    }

    /** Section directory candidate; converted to bytes on finish. */
    private static final class SectionHeader {
        private final int m_type;
        private final int m_stride;
        private final long m_byte_offset;
        private final long m_element_count;
        private final long m_byte_size;

        private SectionHeader(int type, int stride, long byteOffset, long elementCount,
                              long byteSize) {
            m_type = type;
            m_stride = stride;
            m_byte_offset = byteOffset;
            m_element_count = elementCount;
            m_byte_size = byteSize;
        }
    }
}
