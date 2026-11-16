package BarriEww.Core.Rendering.Materials;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Identifies one material selection of a pass: the object, the material slot and the purpose.
 * Zero object identity is reserved for view-wide or fullscreen work.
 */
public final class MaterialSelectionKey implements Comparable<MaterialSelectionKey> {
    private final long m_object_identifier;
    private final int m_material_slot_index;
    private final MaterialPurpose m_purpose;

    /**
     * @param long objectIdentifier Object identity, or zero for view-wide work
     * @param int materialSlotIndex Material slot inside that object; non-negative
     * @param MaterialPurpose purpose Purpose the selection was made for
     * @throws IllegalArgumentException When the object identity or slot is out of range
     */
    public MaterialSelectionKey(long objectIdentifier, int materialSlotIndex,
                                MaterialPurpose purpose) {
        if (objectIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "objectIdentifier must not be negative: " + objectIdentifier);
        }
        if (materialSlotIndex < 0) {
            throw new IllegalArgumentException(
                    "materialSlotIndex must not be negative: " + materialSlotIndex);
        }
        m_object_identifier = objectIdentifier;
        m_material_slot_index = materialSlotIndex;
        m_purpose = Objects.requireNonNull(purpose, "purpose");
    }

    /**
     * @return long Object identity, or zero for view-wide work
     */
    public long getObjectIdentifier() {
        return m_object_identifier;
    }

    /**
     * @return int Material slot inside that object
     */
    public int getMaterialSlotIndex() {
        return m_material_slot_index;
    }

    /**
     * @return MaterialPurpose Purpose the selection was made for
     */
    public MaterialPurpose getPurpose() {
        return m_purpose;
    }

    @Override
    public int compareTo(MaterialSelectionKey otherKey) {
        int objectComparison = Long.compare(m_object_identifier, otherKey.m_object_identifier);
        if (objectComparison != 0) {
            return objectComparison;
        }
        int slotComparison = Integer.compare(m_material_slot_index,
                otherKey.m_material_slot_index);
        if (slotComparison != 0) {
            return slotComparison;
        }
        return m_purpose.compareTo(otherKey.m_purpose);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MaterialSelectionKey otherKey)) {
            return false;
        }
        return m_object_identifier == otherKey.m_object_identifier
                && m_material_slot_index == otherKey.m_material_slot_index
                && m_purpose == otherKey.m_purpose;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_object_identifier, m_material_slot_index, m_purpose);
    }

    @Override
    public String toString() {
        return "MaterialSelectionKey[object=" + m_object_identifier + ", slot="
                + m_material_slot_index + ", purpose=" + m_purpose + "]";
    }
}
