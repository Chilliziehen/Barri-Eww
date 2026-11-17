package BarriEww.Core.Rendering.Materials;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One drawable range of the expanded vertex representation. It is never a source index range.
 */
public final class MeshDrawPart {
    private final long m_first_vertex;
    private final long m_vertex_count;
    private final int m_material_slot_index;

    /**
     * @param long firstVertex First expanded vertex; non-negative
     * @param long vertexCount Expanded vertex count; positive
     * @param int materialSlotIndex Material slot; non-negative
     * @throws IllegalArgumentException When a field is negative, the count is not positive, or the
     *         range overflows
     */
    public MeshDrawPart(long firstVertex, long vertexCount, int materialSlotIndex) {
        if (firstVertex < 0L || materialSlotIndex < 0) {
            throw new IllegalArgumentException("Mesh draw part fields must not be negative");
        }
        if (vertexCount <= 0L) {
            throw new IllegalArgumentException("vertexCount must be positive: " + vertexCount);
        }
        try {
            Math.addExact(firstVertex, vertexCount);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Mesh draw part range overflows", overflow);
        }
        m_first_vertex = firstVertex;
        m_vertex_count = vertexCount;
        m_material_slot_index = materialSlotIndex;
    }

    /**
     * @return long First expanded vertex
     */
    public long getFirstVertex() {
        return m_first_vertex;
    }

    /**
     * @return long Expanded vertex count
     */
    public long getVertexCount() {
        return m_vertex_count;
    }

    /**
     * @return int Material slot
     */
    public int getMaterialSlotIndex() {
        return m_material_slot_index;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MeshDrawPart otherPart)) {
            return false;
        }
        return m_first_vertex == otherPart.m_first_vertex
                && m_vertex_count == otherPart.m_vertex_count
                && m_material_slot_index == otherPart.m_material_slot_index;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_first_vertex, m_vertex_count, m_material_slot_index);
    }

    @Override
    public String toString() {
        return "MeshDrawPart[first=" + m_first_vertex + ", count=" + m_vertex_count + ", slot="
                + m_material_slot_index + "]";
    }
}
