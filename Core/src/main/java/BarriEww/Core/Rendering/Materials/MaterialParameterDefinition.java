package BarriEww.Core.Rendering.Materials;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One named parameter inside a material parameter block: its type, element count and byte window.
 */
public final class MaterialParameterDefinition {
    private final String m_name;
    private final MaterialParameterType m_type;
    private final int m_element_count;
    private final int m_byte_offset;
    private final int m_byte_size;

    /**
     * @param String name Parameter name; non-blank
     * @param MaterialParameterType type Parameter type
     * @param int elementCount Element count; positive
     * @param int byteOffset Offset inside the parameter block; non-negative
     * @param int byteSize Size in bytes; positive
     * @throws IllegalArgumentException When the name is blank or a numeric field is out of range
     */
    public MaterialParameterDefinition(String name, MaterialParameterType type, int elementCount,
                                       int byteOffset, int byteSize) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Parameter name must not be blank");
        }
        if (elementCount <= 0 || byteSize <= 0 || byteOffset < 0) {
            throw new IllegalArgumentException("Parameter counts and sizes must be positive");
        }
        m_name = name;
        m_type = Objects.requireNonNull(type, "type");
        m_element_count = elementCount;
        m_byte_offset = byteOffset;
        m_byte_size = byteSize;
    }

    /**
     * @return String Parameter name
     */
    public String getName() {
        return m_name;
    }

    /**
     * @return MaterialParameterType Parameter type
     */
    public MaterialParameterType getType() {
        return m_type;
    }

    /**
     * @return int Element count
     */
    public int getElementCount() {
        return m_element_count;
    }

    /**
     * @return int Offset inside the parameter block
     */
    public int getByteOffset() {
        return m_byte_offset;
    }

    /**
     * @return int Size in bytes
     */
    public int getByteSize() {
        return m_byte_size;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MaterialParameterDefinition otherDefinition)) {
            return false;
        }
        return m_name.equals(otherDefinition.m_name) && m_type == otherDefinition.m_type
                && m_element_count == otherDefinition.m_element_count
                && m_byte_offset == otherDefinition.m_byte_offset
                && m_byte_size == otherDefinition.m_byte_size;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_name, m_type, m_element_count, m_byte_offset, m_byte_size);
    }

    @Override
    public String toString() {
        return "MaterialParameterDefinition[" + m_name + ", " + m_type + ", offset="
                + m_byte_offset + ", bytes=" + m_byte_size + "]";
    }
}
