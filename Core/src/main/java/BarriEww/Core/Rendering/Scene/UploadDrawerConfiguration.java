package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable snapshot; safe to read from preparation and task-building code.
 * Drawer configuration of the explicit upload producer: the builder-issued upload identities in
 * stable order, the destination writes the producer owns, and the total byte count it moves. It
 * never holds the upload bytes; those stay in the resource request batch.
 */
public final class UploadDrawerConfiguration implements PreparedDrawerConfiguration {
    /** Stable drawer type identifier. */
    public static final String m_drawer_type_identifier = "builtin.upload.v1";
    /** Implementation revision of this configuration. */
    public static final long m_implementation_revision = 1L;

    private final List<Long> m_upload_identifiers;
    private final List<ResourceAccess> m_destination_accesses;
    private final long m_total_byte_count;

    /**
     * @param List<Long> uploadIdentifiers Upload identities in stable order
     * @param List<ResourceAccess> destinationAccesses Destination writes of this producer
     * @param long totalByteCount Bytes this producer moves
     * @throws IllegalArgumentException When an identity repeats, is not positive, or the byte
     *         count is negative
     */
    public UploadDrawerConfiguration(List<Long> uploadIdentifiers,
                                     List<ResourceAccess> destinationAccesses,
                                     long totalByteCount) {
        List<Long> copiedIdentifiers = List.copyOf(
                Objects.requireNonNull(uploadIdentifiers, "uploadIdentifiers"));
        LinkedHashSet<Long> seenIdentifiers = new LinkedHashSet<>();
        for (Long uploadIdentifier : copiedIdentifiers) {
            if (uploadIdentifier == null || uploadIdentifier <= 0L) {
                throw new IllegalArgumentException(
                        "Upload identifiers must be positive: " + uploadIdentifier);
            }
            if (!seenIdentifiers.add(uploadIdentifier)) {
                throw new IllegalArgumentException(
                        "Upload identifier repeats: " + uploadIdentifier);
            }
        }
        if (totalByteCount < 0L) {
            throw new IllegalArgumentException("totalByteCount must not be negative");
        }
        m_upload_identifiers = copiedIdentifiers;
        m_destination_accesses = List.copyOf(
                Objects.requireNonNull(destinationAccesses, "destinationAccesses"));
        m_total_byte_count = totalByteCount;
    }

    /**
     * @return List<Long> Upload identities in stable order
     */
    public List<Long> getUploadIdentifiers() {
        return m_upload_identifiers;
    }

    /**
     * @return List<ResourceAccess> Destination writes of this producer
     */
    public List<ResourceAccess> getDestinationAccesses() {
        return m_destination_accesses;
    }

    /**
     * @return long Bytes this producer moves
     */
    public long getTotalByteCount() {
        return m_total_byte_count;
    }

    /**
     * @return int Number of declared uploads
     */
    public int getUploadCount() {
        return m_upload_identifiers.size();
    }

    @Override
    public String getDrawerTypeIdentifier() {
        return m_drawer_type_identifier;
    }

    @Override
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    @Override
    public void validateImmutableSnapshot() {
        List<Long> checkedIdentifiers = new ArrayList<>(m_upload_identifiers);
        if (checkedIdentifiers.size() != new LinkedHashSet<>(checkedIdentifiers).size()) {
            throw new IllegalStateException("Upload identifiers must stay unique");
        }
        if (m_total_byte_count < 0L) {
            throw new IllegalStateException("Upload byte count must stay non-negative");
        }
        for (ResourceAccess access : m_destination_accesses) {
            if (access == null) {
                throw new IllegalStateException("Destination accesses must not contain null");
            }
        }
    }
}
