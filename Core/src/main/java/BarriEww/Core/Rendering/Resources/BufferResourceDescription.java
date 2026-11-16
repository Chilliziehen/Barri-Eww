package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Foundation.CheckedArithmetic;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Foundation.ResourceRangeKind;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete specification of one buffer resource.
 */
public final class BufferResourceDescription implements ResourceDescription {
    private static final Set<ResourceUsage> m_image_only_usage = Set.of(ResourceUsage.SAMPLED,
            ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.DEPTH_STENCIL_ATTACHMENT,
            ResourceUsage.PRESENT);

    private final ResourceOwnership m_ownership;
    private final long m_byte_size;
    private final long m_alignment;
    private final CommandStreamBufferMemoryKind m_memory_kind;
    private final Set<ResourceUsage> m_usage;

    /**
     * @param ResourceOwnership ownership Logical retention policy
     * @param long byteSize Buffer size in bytes; positive
     * @param long alignment Allocation alignment; positive power of two
     * @param CommandStreamBufferMemoryKind memoryKind Memory placement
     * @param Set<ResourceUsage> usage Non-empty usage set without image-only usage
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public BufferResourceDescription(ResourceOwnership ownership, long byteSize, long alignment,
                                     CommandStreamBufferMemoryKind memoryKind,
                                     Set<ResourceUsage> usage) {
        if (byteSize <= 0L) {
            throw new IllegalArgumentException("byteSize must be positive: " + byteSize);
        }
        if (alignment <= 0L || (alignment & (alignment - 1L)) != 0L) {
            throw new IllegalArgumentException(
                    "alignment must be a positive power of two: " + alignment);
        }
        if (memoryKind == CommandStreamBufferMemoryKind.NONE
                && ownership != ResourceOwnership.BORROWED) {
            throw new IllegalArgumentException(
                    "Only borrowed buffers may declare an absent memory placement");
        }
        Set<ResourceUsage> copiedUsage = Set.copyOf(Objects.requireNonNull(usage, "usage"));
        if (copiedUsage.isEmpty()) {
            throw new IllegalArgumentException("Buffer usage must not be empty");
        }
        for (ResourceUsage resourceUsage : copiedUsage) {
            if (m_image_only_usage.contains(resourceUsage)) {
                throw new IllegalArgumentException("Buffer cannot declare image-only usage "
                        + resourceUsage);
            }
        }
        m_ownership = Objects.requireNonNull(ownership, "ownership");
        m_byte_size = byteSize;
        m_alignment = alignment;
        m_memory_kind = Objects.requireNonNull(memoryKind, "memoryKind");
        m_usage = copiedUsage;
    }

    /**
     * @return ResourceKind Always BUFFER
     */
    @Override
    public ResourceKind getResourceKind() {
        return ResourceKind.BUFFER;
    }

    /**
     * @return ResourceOwnership Logical retention policy
     */
    @Override
    public ResourceOwnership getOwnership() {
        return m_ownership;
    }

    /**
     * @return Set<ResourceUsage> Immutable declared usage
     */
    @Override
    public Set<ResourceUsage> getUsage() {
        return m_usage;
    }

    /**
     * @return long Buffer size in bytes
     */
    public long getByteSize() {
        return m_byte_size;
    }

    /**
     * @return long Allocation alignment
     */
    public long getAlignment() {
        return m_alignment;
    }

    /**
     * @return CommandStreamBufferMemoryKind Memory placement
     */
    public CommandStreamBufferMemoryKind getMemoryKind() {
        return m_memory_kind;
    }

    /**
     * @param ResourceRange resourceRange Range that must fit this buffer
     * @throws IllegalArgumentException When the range is not a buffer byte range or leaves it
     */
    @Override
    public void validateRange(ResourceRange resourceRange) {
        Objects.requireNonNull(resourceRange, "resourceRange");
        if (resourceRange.getRangeKind() != ResourceRangeKind.BUFFER_BYTE) {
            throw new IllegalArgumentException("Buffer description requires a buffer range but got "
                    + resourceRange.getRangeKind());
        }
        CheckedArithmetic.requireContainedRange(m_byte_size, resourceRange.getByteOffset(),
                resourceRange.getByteCount());
    }

    /**
     * @return ResourceRange Range covering the complete buffer
     */
    @Override
    public ResourceRange getWholeRange() {
        return ResourceRange.createBufferRange(0L, m_byte_size);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BufferResourceDescription otherDescription)) {
            return false;
        }
        return m_ownership == otherDescription.m_ownership
                && m_byte_size == otherDescription.m_byte_size
                && m_alignment == otherDescription.m_alignment
                && m_memory_kind == otherDescription.m_memory_kind
                && m_usage.equals(otherDescription.m_usage);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_ownership, m_byte_size, m_alignment, m_memory_kind, m_usage);
    }

    @Override
    public String toString() {
        return "BufferResourceDescription[" + m_byte_size + " bytes, alignment=" + m_alignment
                + ", memory=" + m_memory_kind + ", ownership=" + m_ownership + ", usage="
                + m_usage + "]";
    }
}
