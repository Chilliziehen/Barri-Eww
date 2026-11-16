package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Exact logical version of one resource. Physical backing generations never substitute for it.
 */
public final class ResourceVersionReference {
    private final ResourceHandle m_resource_handle;
    private final long m_description_revision;
    private final long m_content_version;

    /**
     * @param ResourceHandle resourceHandle Complete logical handle
     * @param long descriptionRevision Published description revision; positive
     * @param long contentVersion Published content version; positive
     * @throws IllegalArgumentException When a version is not positive
     */
    public ResourceVersionReference(ResourceHandle resourceHandle, long descriptionRevision,
                                    long contentVersion) {
        if (descriptionRevision <= 0L || contentVersion <= 0L) {
            throw new IllegalArgumentException("Versions must be positive: description="
                    + descriptionRevision + ", content=" + contentVersion);
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_description_revision = descriptionRevision;
        m_content_version = contentVersion;
    }

    /**
     * @return ResourceHandle Complete logical handle
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return long Published description revision
     */
    public long getDescriptionRevision() {
        return m_description_revision;
    }

    /**
     * @return long Published content version
     */
    public long getContentVersion() {
        return m_content_version;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceVersionReference otherReference)) {
            return false;
        }
        return m_description_revision == otherReference.m_description_revision
                && m_content_version == otherReference.m_content_version
                && m_resource_handle.equals(otherReference.m_resource_handle);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_resource_handle, m_description_revision, m_content_version);
    }

    @Override
    public String toString() {
        return "ResourceVersionReference[" + m_resource_handle + ", description="
                + m_description_revision + ", content=" + m_content_version + "]";
    }
}
