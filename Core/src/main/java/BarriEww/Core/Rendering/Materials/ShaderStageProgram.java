package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Bindings.ShaderStage;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One compiled backend shader program. Source compilation never happens in a worker; the bytes are
 * already the product of the offline toolchain.
 */
public final class ShaderStageProgram {
    private static final int m_maximum_program_byte_count = 16 * 1024 * 1024;

    private final ShaderStage m_stage;
    private final String m_entry_point;
    private final byte[] m_program_bytes;

    /**
     * @param ShaderStage stage Pipeline stage of this program
     * @param String entryPoint Entry point symbol; non-blank
     * @param byte[] programBytes Compiled program bytes; non-empty and within budget
     * @throws IllegalArgumentException When the entry point is blank or the program size is
     *         outside its budget
     */
    public ShaderStageProgram(ShaderStage stage, String entryPoint, byte[] programBytes) {
        if (entryPoint == null || entryPoint.isBlank()) {
            throw new IllegalArgumentException("entryPoint must not be blank");
        }
        Objects.requireNonNull(programBytes, "programBytes");
        if (programBytes.length == 0 || programBytes.length > m_maximum_program_byte_count) {
            throw new IllegalArgumentException(
                    "programBytes length is outside its budget: " + programBytes.length);
        }
        m_stage = Objects.requireNonNull(stage, "stage");
        m_entry_point = entryPoint;
        m_program_bytes = programBytes.clone();
    }

    /**
     * @return ShaderStage Pipeline stage of this program
     */
    public ShaderStage getStage() {
        return m_stage;
    }

    /**
     * @return String Entry point symbol
     */
    public String getEntryPoint() {
        return m_entry_point;
    }

    /**
     * @return byte[] Defensive copy of the compiled program
     */
    public byte[] getProgramBytes() {
        return m_program_bytes.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ShaderStageProgram otherProgram)) {
            return false;
        }
        return m_stage == otherProgram.m_stage
                && m_entry_point.equals(otherProgram.m_entry_point)
                && java.util.Arrays.equals(m_program_bytes, otherProgram.m_program_bytes);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(m_stage, m_entry_point)
                + java.util.Arrays.hashCode(m_program_bytes);
    }

    @Override
    public String toString() {
        return "ShaderStageProgram[" + m_stage + ", " + m_entry_point + ", "
                + m_program_bytes.length + " bytes]";
    }
}
