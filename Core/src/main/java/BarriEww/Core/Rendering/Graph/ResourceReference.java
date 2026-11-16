package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Declares where a pass reads or writes: one logical leaf with a range, or a symbolic collection
 * whose members are only expanded after Freeze.
 */
public final class ResourceReference {
    private static final int m_maximum_member_key_length = 128;

    private final ResourceReferenceKind m_reference_kind;
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_resource_range;
    private final long m_resource_node_identifier;
    private final List<String> m_member_keys;

    private ResourceReference(ResourceReferenceKind referenceKind, ResourceHandle resourceHandle,
                              ResourceRange resourceRange, long resourceNodeIdentifier,
                              List<String> memberKeys) {
        m_reference_kind = referenceKind;
        m_resource_handle = resourceHandle;
        m_resource_range = resourceRange;
        m_resource_node_identifier = resourceNodeIdentifier;
        m_member_keys = memberKeys;
    }

    /**
     * @param ResourceHandle resourceHandle Leaf handle; non-null
     * @param ResourceRange resourceRange Range that must fit the leaf description
     * @return ResourceReference Leaf reference
     */
    public static ResourceReference forLeaf(ResourceHandle resourceHandle,
                                            ResourceRange resourceRange) {
        return new ResourceReference(ResourceReferenceKind.LEAF,
                Objects.requireNonNull(resourceHandle, "resourceHandle"),
                Objects.requireNonNull(resourceRange, "resourceRange"), 0L, List.of());
    }

    /**
     * @param long resourceNodeIdentifier Symbolic collection identity; positive
     * @param List<String> memberKeys Stable member keys; empty means every member
     * @return ResourceReference Collection reference
     * @throws IllegalArgumentException When the identity is not positive, a key is blank, too long
     *         or duplicated
     */
    public static ResourceReference forCollection(long resourceNodeIdentifier,
                                                  List<String> memberKeys) {
        if (resourceNodeIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "resourceNodeIdentifier must be positive: " + resourceNodeIdentifier);
        }
        LinkedHashSet<String> uniqueKeys = new LinkedHashSet<>();
        for (String memberKey : Objects.requireNonNull(memberKeys, "memberKeys")) {
            if (memberKey == null || memberKey.isBlank()) {
                throw new IllegalArgumentException("Member keys must not be blank");
            }
            if (memberKey.length() > m_maximum_member_key_length) {
                throw new IllegalArgumentException(
                        "Member key exceeds the budget: " + memberKey.length());
            }
            if (!uniqueKeys.add(memberKey)) {
                throw new IllegalArgumentException("Duplicate member key: " + memberKey);
            }
        }
        return new ResourceReference(ResourceReferenceKind.RESOURCE_COLLECTION, null, null,
                resourceNodeIdentifier, List.copyOf(uniqueKeys));
    }

    /**
     * @return ResourceReferenceKind Declared reference kind
     */
    public ResourceReferenceKind getReferenceKind() {
        return m_reference_kind;
    }

    /**
     * @return ResourceHandle Leaf handle
     * @throws IllegalStateException When this reference is a collection
     */
    public ResourceHandle getResourceHandle() {
        requireLeaf();
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Leaf range
     * @throws IllegalStateException When this reference is a collection
     */
    public ResourceRange getRange() {
        requireLeaf();
        return m_resource_range;
    }

    /**
     * @return long Collection identity
     * @throws IllegalStateException When this reference is a leaf
     */
    public long getResourceNodeIdentifier() {
        if (m_reference_kind != ResourceReferenceKind.RESOURCE_COLLECTION) {
            throw new IllegalStateException("Leaf references have no collection identity");
        }
        return m_resource_node_identifier;
    }

    /**
     * @return List<String> Immutable requested member keys; empty means all members
     */
    public List<String> getMemberKeys() {
        return m_member_keys;
    }

    private void requireLeaf() {
        if (m_reference_kind != ResourceReferenceKind.LEAF) {
            throw new IllegalStateException("Collection references have no leaf handle");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceReference otherReference)) {
            return false;
        }
        return m_reference_kind == otherReference.m_reference_kind
                && m_resource_node_identifier == otherReference.m_resource_node_identifier
                && Objects.equals(m_resource_handle, otherReference.m_resource_handle)
                && Objects.equals(m_resource_range, otherReference.m_resource_range)
                && m_member_keys.equals(otherReference.m_member_keys);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_reference_kind, m_resource_handle, m_resource_range,
                m_resource_node_identifier, m_member_keys);
    }

    @Override
    public String toString() {
        if (m_reference_kind == ResourceReferenceKind.LEAF) {
            return "ResourceReference[leaf " + m_resource_handle + ", " + m_resource_range + "]";
        }
        return "ResourceReference[collection " + m_resource_node_identifier + ", keys="
                + m_member_keys + "]";
    }
}
