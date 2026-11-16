package BarriEww.Core.Rendering.Materials;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete parameter block layout of one material shader interface. Definitions must not overlap
 * and the block must fit the declared byte size.
 */
public final class MaterialParameterSchema {
    private final long m_interface_version;
    private final int m_byte_size;
    private final List<MaterialParameterDefinition> m_definitions;

    /**
     * @param long interfaceVersion Shader interface version; positive
     * @param int byteSize Complete parameter block size; positive
     * @param List<MaterialParameterDefinition> definitions Definitions with unique names
     * @throws IllegalArgumentException When a name repeats, a range overlaps or the block is
     *         exceeded
     */
    public MaterialParameterSchema(long interfaceVersion, int byteSize,
                                   List<MaterialParameterDefinition> definitions) {
        if (interfaceVersion <= 0L || byteSize <= 0) {
            throw new IllegalArgumentException(
                    "Interface version and byte size must be positive");
        }
        List<MaterialParameterDefinition> copiedDefinitions = List.copyOf(
                Objects.requireNonNull(definitions, "definitions"));
        List<String> observedNames = new ArrayList<>();
        List<int[]> observedRanges = new ArrayList<>();
        for (MaterialParameterDefinition definition : copiedDefinitions) {
            if (observedNames.contains(definition.getName())) {
                throw new IllegalArgumentException(
                        "Duplicate parameter name: " + definition.getName());
            }
            observedNames.add(definition.getName());
            int rangeEnd = definition.getByteOffset() + definition.getByteSize();
            if (rangeEnd > byteSize) {
                throw new IllegalArgumentException("Parameter " + definition.getName()
                        + " leaves the parameter block");
            }
            for (int[] observedRange : observedRanges) {
                boolean overlaps = definition.getByteOffset() < observedRange[1]
                        && observedRange[0] < rangeEnd;
                if (overlaps) {
                    throw new IllegalArgumentException("Parameter " + definition.getName()
                            + " overlaps another parameter");
                }
            }
            observedRanges.add(new int[] {definition.getByteOffset(), rangeEnd});
        }
        m_interface_version = interfaceVersion;
        m_byte_size = byteSize;
        m_definitions = copiedDefinitions;
    }

    /**
     * @return long Shader interface version
     */
    public long getInterfaceVersion() {
        return m_interface_version;
    }

    /**
     * @return int Complete parameter block size
     */
    public int getByteSize() {
        return m_byte_size;
    }

    /**
     * @return List<MaterialParameterDefinition> Immutable definitions
     */
    public List<MaterialParameterDefinition> getDefinitions() {
        return m_definitions;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MaterialParameterSchema otherSchema)) {
            return false;
        }
        return m_interface_version == otherSchema.m_interface_version
                && m_byte_size == otherSchema.m_byte_size
                && m_definitions.equals(otherSchema.m_definitions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_interface_version, m_byte_size, m_definitions);
    }

    @Override
    public String toString() {
        return "MaterialParameterSchema[interface=" + m_interface_version + ", bytes="
                + m_byte_size + ", definitions=" + m_definitions.size() + "]";
    }
}
