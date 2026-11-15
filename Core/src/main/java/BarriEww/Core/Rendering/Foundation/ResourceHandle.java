package BarriEww.Core.Rendering.Foundation;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Stable logical identity of one registered resource. The handle never owns device memory and
 * stays comparable after its slot is destroyed, while any registry resolution must then fail.
 */
public final class ResourceHandle {
    private final long m_registry_identifier;
    private final int m_slot_index;
    private final long m_slot_generation;
    private final ResourceKind m_resource_kind;

    /**
     * @param long registryIdentifier Registry that owns the slot; must be positive
     * @param int slotIndex Zero-based slot inside that registry
     * @param long slotGeneration Symbolic generation of the slot lifetime; must be positive
     * @param ResourceKind resourceKind Kind of resource the slot stores
     * @throws IllegalArgumentException When a scalar field is outside its domain
     * @throws NullPointerException When resourceKind is null
     */
    public ResourceHandle(long registryIdentifier, int slotIndex, long slotGeneration,
                          ResourceKind resourceKind) {
        if (registryIdentifier <= 0L || slotIndex < 0 || slotGeneration <= 0L) {
            throw new IllegalArgumentException("Invalid logical resource identity: registry="
                    + registryIdentifier + ", slot=" + slotIndex + ", generation="
                    + slotGeneration);
        }
        m_registry_identifier = registryIdentifier;
        m_slot_index = slotIndex;
        m_slot_generation = slotGeneration;
        m_resource_kind = Objects.requireNonNull(resourceKind, "resourceKind");
    }

    /**
     * @return long Registry identifier that owns this slot
     */
    public long getRegistryIdentifier() {
        return m_registry_identifier;
    }

    /**
     * @return int Zero-based slot index; meaningful only together with the generation
     */
    public int getSlotIndex() {
        return m_slot_index;
    }

    /**
     * @return long Symbolic generation of this slot lifetime
     */
    public long getSlotGeneration() {
        return m_slot_generation;
    }

    /**
     * @return ResourceKind Kind of resource this handle addresses
     */
    public ResourceKind getResourceKind() {
        return m_resource_kind;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceHandle otherHandle)) {
            return false;
        }
        return m_registry_identifier == otherHandle.m_registry_identifier
                && m_slot_index == otherHandle.m_slot_index
                && m_slot_generation == otherHandle.m_slot_generation
                && m_resource_kind == otherHandle.m_resource_kind;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_registry_identifier, m_slot_index, m_slot_generation,
                m_resource_kind);
    }

    @Override
    public String toString() {
        return "ResourceHandle[registry=" + m_registry_identifier + ", slot=" + m_slot_index
                + ", generation=" + m_slot_generation + ", kind=" + m_resource_kind + "]";
    }
}
