package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One symbolic member of a resource collection, such as one shadow view or one geometry part.
 * Metadata carries user configuration only; it never references undeclared GPU resources.
 */
public final class ResourceMember {
    private static final int m_maximum_member_key_length = 128;

    private final String m_member_key;
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_resource_range;
    private final byte[] m_metadata_bytes;
    private final int m_metadata_schema_version;

    /**
     * @param String memberKey Stable member key; non-blank and within budget
     * @param ResourceHandle resourceHandle Image or buffer leaf
     * @param ResourceRange resourceRange Range that fits the leaf description
     * @param byte[] metadataBytes User metadata; copied, may be empty
     * @param int metadataSchemaVersion Metadata schema version; positive
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public ResourceMember(String memberKey, ResourceHandle resourceHandle,
                          ResourceRange resourceRange, byte[] metadataBytes,
                          int metadataSchemaVersion) {
        if (memberKey == null || memberKey.isBlank()) {
            throw new IllegalArgumentException("memberKey must not be blank");
        }
        if (memberKey.length() > m_maximum_member_key_length) {
            throw new IllegalArgumentException("memberKey exceeds the budget: " + memberKey.length());
        }
        if (metadataSchemaVersion <= 0) {
            throw new IllegalArgumentException(
                    "metadataSchemaVersion must be positive: " + metadataSchemaVersion);
        }
        m_member_key = memberKey;
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_resource_range = Objects.requireNonNull(resourceRange, "resourceRange");
        m_metadata_bytes = Objects.requireNonNull(metadataBytes, "metadataBytes").clone();
        m_metadata_schema_version = metadataSchemaVersion;
    }

    /**
     * @return String Stable member key
     */
    public String getMemberKey() {
        return m_member_key;
    }

    /**
     * @return ResourceHandle Leaf this member addresses
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Range this member addresses
     */
    public ResourceRange getRange() {
        return m_resource_range;
    }

    /**
     * @return byte[] Defensive copy of the member metadata
     */
    public byte[] getMetadataBytes() {
        return m_metadata_bytes.clone();
    }

    /**
     * @return int Metadata schema version
     */
    public int getMetadataSchemaVersion() {
        return m_metadata_schema_version;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceMember otherMember)) {
            return false;
        }
        return m_member_key.equals(otherMember.m_member_key)
                && m_resource_handle.equals(otherMember.m_resource_handle)
                && m_resource_range.equals(otherMember.m_resource_range)
                && java.util.Arrays.equals(m_metadata_bytes, otherMember.m_metadata_bytes)
                && m_metadata_schema_version == otherMember.m_metadata_schema_version;
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(m_member_key, m_resource_handle, m_resource_range,
                m_metadata_schema_version) + java.util.Arrays.hashCode(m_metadata_bytes);
    }

    @Override
    public String toString() {
        return "ResourceMember[" + m_member_key + ", " + m_resource_handle + ", "
                + m_resource_range + ", schema=" + m_metadata_schema_version + "]";
    }
}
