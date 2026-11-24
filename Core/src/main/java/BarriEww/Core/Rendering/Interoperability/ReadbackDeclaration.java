package BarriEww.Core.Rendering.Interoperability;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One explicit readback request of a realized frame: the named output the caller wants to read and
 * the byte window inside that output. The name travels in DATA_BYTES; the bytes travel back in the
 * response data section.
 */
public final class ReadbackDeclaration {
    private final String m_output_name;
    private final long m_byte_offset;
    private final int m_byte_count;

    /**
     * @param String outputName Named READBACK output of the frozen plan
     * @param long byteOffset Offset inside that output; non-negative
     * @param int byteCount Bytes to read; positive
     * @throws IllegalArgumentException When the name is blank, the offset is negative or the count
     *         is not positive
     */
    public ReadbackDeclaration(String outputName, long byteOffset, int byteCount) {
        if (outputName == null || outputName.isBlank()) {
            throw new IllegalArgumentException("outputName must not be blank");
        }
        if (byteOffset < 0L) {
            throw new IllegalArgumentException("byteOffset must not be negative: " + byteOffset);
        }
        if (byteCount <= 0) {
            throw new IllegalArgumentException("byteCount must be positive: " + byteCount);
        }
        m_output_name = outputName;
        m_byte_offset = byteOffset;
        m_byte_count = byteCount;
    }

    /**
     * @return String Named READBACK output
     */
    public String getOutputName() {
        return m_output_name;
    }

    /**
     * @return long Offset inside that output
     */
    public long getByteOffset() {
        return m_byte_offset;
    }

    /**
     * @return int Bytes to read
     */
    public int getByteCount() {
        return m_byte_count;
    }

    /**
     * @return byte[] UTF-8 bytes of the output name, exactly the bytes written into DATA_BYTES
     */
    public byte[] getOutputNameBytes() {
        return m_output_name.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ReadbackDeclaration otherDeclaration)) {
            return false;
        }
        return m_byte_offset == otherDeclaration.m_byte_offset
                && m_byte_count == otherDeclaration.m_byte_count
                && m_output_name.equals(otherDeclaration.m_output_name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_output_name, m_byte_offset, m_byte_count);
    }
}
