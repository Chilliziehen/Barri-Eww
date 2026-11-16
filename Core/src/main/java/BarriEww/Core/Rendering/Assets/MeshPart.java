package BarriEww.Core.Rendering.Assets;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Index range and material slot of one part of a mesh. It describes source indices, never the
 * expanded vertex layout used for drawing.
 */
public final class MeshPart {
    private final long m_first_index;
    private final long m_index_count;
    private final int m_material_slot_index;

    /**
     * @param long firstIndex First index of this part; non-negative
     * @param long indexCount Index count of this part; non-negative
     * @param int materialSlotIndex Material slot of this part; non-negative
     * @throws IllegalArgumentException When a field is negative or the range overflows
     */
    public MeshPart(long firstIndex, long indexCount, int materialSlotIndex) {
        if (firstIndex < 0L || indexCount < 0L || materialSlotIndex < 0) {
            throw new IllegalArgumentException("Mesh part fields must not be negative");
        }
        try {
            Math.addExact(firstIndex, indexCount);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Mesh part index range overflows", overflow);
        }
        m_first_index = firstIndex;
        m_index_count = indexCount;
        m_material_slot_index = materialSlotIndex;
    }

    /**
     * @return long First index of this part
     */
    public long getFirstIndex() {
        return m_first_index;
    }

    /**
     * @return long Index count of this part
     */
    public long getIndexCount() {
        return m_index_count;
    }

    /**
     * @return int Material slot of this part
     */
    public int getMaterialSlotIndex() {
        return m_material_slot_index;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MeshPart otherPart)) {
            return false;
        }
        return m_first_index == otherPart.m_first_index
                && m_index_count == otherPart.m_index_count
                && m_material_slot_index == otherPart.m_material_slot_index;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_first_index, m_index_count, m_material_slot_index);
    }

    @Override
    public String toString() {
        return "MeshPart[first=" + m_first_index + ", count=" + m_index_count + ", slot="
                + m_material_slot_index + "]";
    }
}
