package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Logical composition such as a material or a mesh. It is never directly allocatable as an image
 * or a buffer; dependents expand it before any physical access.
 */
public final class CompositeResourceDescription implements ResourceDescription {
    private final ResourceKind m_resource_kind;
    private final ResourceOwnership m_ownership;

    /**
     * @param ResourceKind resourceKind MATERIAL or MESH
     * @param ResourceOwnership ownership Logical retention policy
     * @throws IllegalArgumentException When the kind is not a composite kind
     */
    public CompositeResourceDescription(ResourceKind resourceKind, ResourceOwnership ownership) {
        if (resourceKind != ResourceKind.MATERIAL && resourceKind != ResourceKind.MESH) {
            throw new IllegalArgumentException(
                    "Composite descriptions cover MATERIAL and MESH only: " + resourceKind);
        }
        m_resource_kind = resourceKind;
        m_ownership = Objects.requireNonNull(ownership, "ownership");
    }

    /**
     * @return ResourceKind MATERIAL or MESH
     */
    @Override
    public ResourceKind getResourceKind() {
        return m_resource_kind;
    }

    /**
     * @return ResourceOwnership Logical retention policy
     */
    @Override
    public ResourceOwnership getOwnership() {
        return m_ownership;
    }

    /**
     * @return Set<ResourceUsage> Always the immutable empty set
     */
    @Override
    public Set<ResourceUsage> getUsage() {
        return Set.of();
    }

    /**
     * @param ResourceRange resourceRange Any range
     * @throws IllegalArgumentException Always: composites must be expanded first
     */
    @Override
    public void validateRange(ResourceRange resourceRange) {
        throw new IllegalArgumentException(
                "Composite resources cannot be accessed directly; expand their dependencies");
    }

    /**
     * @return ResourceRange Never returns: composites must be expanded first
     * @throws IllegalArgumentException Always
     */
    @Override
    public ResourceRange getWholeRange() {
        throw new IllegalArgumentException(
                "Composite resources have no addressable whole range");
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CompositeResourceDescription otherDescription)) {
            return false;
        }
        return m_resource_kind == otherDescription.m_resource_kind
                && m_ownership == otherDescription.m_ownership;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_resource_kind, m_ownership);
    }

    @Override
    public String toString() {
        return "CompositeResourceDescription[" + m_resource_kind + ", ownership=" + m_ownership
                + "]";
    }
}
