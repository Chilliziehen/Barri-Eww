package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish into a request batch.
 * Physical requirement of one canonical leaf for one execution, with the real producer completions
 * that must be awaited before it can be read.
 */
public final class ResourceRequestEntry {
    private final ResourceHandle m_resource_handle;
    private final long m_description_revision;
    private final long m_content_version;
    private final ResourceDescription m_description;
    private final List<ResourceRange> m_initial_content_ranges;
    private final List<CompletionToken> m_producer_completions;
    private final long m_external_registration_identifier;

    /**
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param long descriptionRevision Published description revision; positive
     * @param long contentVersion Published content version; positive
     * @param ResourceDescription description Published description
     * @param List<ResourceRange> initialContentRanges Ranges the owner initializes
     * @param List<CompletionToken> producerCompletions Real accepted producer tokens
     * @param long externalRegistrationIdentifier Borrowed registration identity, or zero
     * @throws IllegalArgumentException When a version is not positive, the description kind
     *         differs, or a borrowed registration is inconsistent
     */
    public ResourceRequestEntry(ResourceHandle resourceHandle, long descriptionRevision,
                                long contentVersion, ResourceDescription description,
                                List<ResourceRange> initialContentRanges,
                                List<CompletionToken> producerCompletions,
                                long externalRegistrationIdentifier) {
        if (descriptionRevision <= 0L || contentVersion <= 0L) {
            throw new IllegalArgumentException("Entry versions must be positive");
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_description = Objects.requireNonNull(description, "description");
        if (resourceHandle.getResourceKind() != description.getResourceKind()) {
            throw new IllegalArgumentException("Entry handle kind differs from its description");
        }
        if (externalRegistrationIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "externalRegistrationIdentifier must not be negative");
        }
        boolean isBorrowed = description.getOwnership() == ResourceOwnership.BORROWED;
        if (isBorrowed && externalRegistrationIdentifier == 0L) {
            throw new IllegalArgumentException(
                    "Borrowed entries need an external registration identity");
        }
        if (!isBorrowed && externalRegistrationIdentifier != 0L) {
            throw new IllegalArgumentException(
                    "Only borrowed entries carry an external registration identity");
        }
        m_description_revision = descriptionRevision;
        m_content_version = contentVersion;
        m_initial_content_ranges = List.copyOf(
                Objects.requireNonNull(initialContentRanges, "initialContentRanges"));
        m_producer_completions = List.copyOf(
                Objects.requireNonNull(producerCompletions, "producerCompletions"));
        m_external_registration_identifier = externalRegistrationIdentifier;
    }

    /**
     * @return ResourceHandle Canonical leaf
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

    /**
     * @return ResourceDescription Published description
     */
    public ResourceDescription getDescription() {
        return m_description;
    }

    /**
     * @return List<ResourceRange> Immutable initialized ranges
     */
    public List<ResourceRange> getInitialContentRanges() {
        return m_initial_content_ranges;
    }

    /**
     * @return List<CompletionToken> Immutable real producer completions
     */
    public List<CompletionToken> getProducerCompletions() {
        return m_producer_completions;
    }

    /**
     * @return long Borrowed registration identity, or zero
     */
    public long getExternalRegistrationIdentifier() {
        return m_external_registration_identifier;
    }
}
