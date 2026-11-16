package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One published logical version of a resource. Initial content ranges are the owner's content
 * contract, never evidence that GPU work completed.
 */
public final class LogicalResourceRecord {
    private final ResourceHandle m_resource_handle;
    private final ResourceDescription m_description;
    private final long m_description_revision;
    private final long m_content_version;
    private final List<ResourceHandle> m_dependency_handles;
    private final List<ResourceRange> m_initial_content_ranges;
    private final long m_provider_identifier;

    /**
     * @param ResourceHandle resourceHandle Complete logical handle
     * @param ResourceDescription description Complete specification
     * @param long descriptionRevision Version of this description; positive
     * @param long contentVersion Version of this content; positive
     * @param List<ResourceHandle> dependencyHandles Composite dependencies, deduplicated
     * @param List<ResourceRange> initialContentRanges Valid ranges this record initializes
     * @param long providerIdentifier Provider allowed to edit this record; positive
     * @throws IllegalArgumentException When versions are not positive, the kind differs, a range
     *         does not fit, or a composite depends on itself
     */
    public LogicalResourceRecord(ResourceHandle resourceHandle, ResourceDescription description,
                                 long descriptionRevision, long contentVersion,
                                 List<ResourceHandle> dependencyHandles,
                                 List<ResourceRange> initialContentRanges,
                                 long providerIdentifier) {
        if (descriptionRevision <= 0L || contentVersion <= 0L) {
            throw new IllegalArgumentException("Record versions must be positive");
        }
        if (providerIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "providerIdentifier must be positive: " + providerIdentifier);
        }
        ResourceHandle checkedHandle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        ResourceDescription checkedDescription = Objects.requireNonNull(description, "description");
        if (checkedHandle.getResourceKind() != checkedDescription.getResourceKind()) {
            throw new IllegalArgumentException("Handle kind " + checkedHandle.getResourceKind()
                    + " does not match description kind " + checkedDescription.getResourceKind());
        }
        List<ResourceRange> copiedRanges = List.copyOf(
                Objects.requireNonNull(initialContentRanges, "initialContentRanges"));
        for (ResourceRange initialContentRange : copiedRanges) {
            checkedDescription.validateRange(initialContentRange);
        }
        LinkedHashSet<ResourceHandle> uniqueDependencies = new LinkedHashSet<>(
                Objects.requireNonNull(dependencyHandles, "dependencyHandles"));
        if (uniqueDependencies.contains(checkedHandle)) {
            throw new IllegalArgumentException("A resource cannot depend on itself");
        }
        m_resource_handle = checkedHandle;
        m_description = checkedDescription;
        m_description_revision = descriptionRevision;
        m_content_version = contentVersion;
        m_dependency_handles = List.copyOf(new ArrayList<>(uniqueDependencies));
        m_initial_content_ranges = copiedRanges;
        m_provider_identifier = providerIdentifier;
    }

    /**
     * @return ResourceHandle Complete logical handle
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceDescription Complete specification
     */
    public ResourceDescription getDescription() {
        return m_description;
    }

    /**
     * @return long Description revision
     */
    public long getDescriptionRevision() {
        return m_description_revision;
    }

    /**
     * @return long Content version
     */
    public long getContentVersion() {
        return m_content_version;
    }

    /**
     * @return List<ResourceHandle> Immutable deduplicated dependency handles
     */
    public List<ResourceHandle> getDependencyHandles() {
        return m_dependency_handles;
    }

    /**
     * @return List<ResourceRange> Immutable initialized ranges
     */
    public List<ResourceRange> getInitialContentRanges() {
        return m_initial_content_ranges;
    }

    /**
     * @return long Provider allowed to edit this record
     */
    public long getProviderIdentifier() {
        return m_provider_identifier;
    }

    /**
     * @param ResourceDescription description Replacement specification
     * @param List<ResourceHandle> dependencyHandles Replacement dependencies
     * @param List<ResourceRange> initialContentRanges Replacement initialized ranges
     * @param long providerIdentifier Provider requesting the replacement
     * @return LogicalResourceRecord Replacement record with the next description revision
     * @throws IllegalArgumentException When the kind changes or the provider differs
     */
    public LogicalResourceRecord replaceDescription(ResourceDescription description,
                                                    List<ResourceHandle> dependencyHandles,
                                                    List<ResourceRange> initialContentRanges,
                                                    long providerIdentifier) {
        if (providerIdentifier != m_provider_identifier) {
            throw new IllegalArgumentException("Only the owning provider may edit this record");
        }
        if (description.getResourceKind() != m_description.getResourceKind()) {
            throw new IllegalArgumentException("Replacing a description cannot change its kind");
        }
        return new LogicalResourceRecord(m_resource_handle, description,
                m_description_revision + 1L, m_content_version, dependencyHandles,
                initialContentRanges, m_provider_identifier);
    }

    /**
     * @param long contentVersion Replacement content version; strictly greater than the current one
     * @param List<ResourceRange> initialContentRanges Replacement initialized ranges
     * @return LogicalResourceRecord Replacement record with the next content version
     * @throws IllegalArgumentException When the version does not advance
     */
    public LogicalResourceRecord replaceContent(long contentVersion,
                                                List<ResourceRange> initialContentRanges) {
        if (contentVersion <= m_content_version) {
            throw new IllegalArgumentException("Content version must advance: current="
                    + m_content_version + ", requested=" + contentVersion);
        }
        return new LogicalResourceRecord(m_resource_handle, m_description, m_description_revision,
                contentVersion, m_dependency_handles, initialContentRanges,
                m_provider_identifier);
    }
}
