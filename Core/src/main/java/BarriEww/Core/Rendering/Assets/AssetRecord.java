package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Coordination-thread private mutable record; never shared with workers.
 * One asset's mutable coordinator state: load state, request generation, published version, pin
 * bookkeeping and candidate dependency leases. It owns no device object.
 */
final class AssetRecord {
    private final AssetIdentifier m_identifier;
    private final AssetType m_type;
    private AssetLoadState m_load_state = AssetLoadState.UNREQUESTED;
    private long m_request_generation;
    private long m_next_content_version = 1L;
    private AssetVersion m_published_version;
    private DecodedAssetCandidate m_waiting_candidate;
    private final List<AssetLease> m_candidate_dependency_leases = new ArrayList<>();
    private final Map<Long, List<AssetLease>> m_version_dependency_leases = new HashMap<>();
    private RenderingFailure m_last_failure;
    private int m_retained_references;
    private final Map<Long, AssetVersion> m_pinned_versions = new HashMap<>();
    private final Map<Long, Integer> m_version_lease_counts = new HashMap<>();
    private CancellationToken m_load_cancellation;

    AssetRecord(AssetIdentifier identifier, AssetType type) {
        m_identifier = Objects.requireNonNull(identifier, "identifier");
        m_type = Objects.requireNonNull(type, "type");
    }

    AssetIdentifier getIdentifier() {
        return m_identifier;
    }

    AssetType getType() {
        return m_type;
    }

    AssetLoadState getLoadState() {
        return m_load_state;
    }

    void setLoadState(AssetLoadState loadState) {
        m_load_state = Objects.requireNonNull(loadState, "loadState");
    }

    long getRequestGeneration() {
        return m_request_generation;
    }

    long beginRequestGeneration() {
        if (m_request_generation == Long.MAX_VALUE) {
            throw new IllegalStateException("Request generation space is exhausted");
        }
        m_request_generation = m_request_generation + 1L;
        return m_request_generation;
    }

    long getNextContentVersion() {
        return m_next_content_version;
    }

    long advanceContentVersion() {
        if (m_next_content_version == Long.MAX_VALUE) {
            throw new IllegalStateException("Content version space is exhausted");
        }
        long contentVersion = m_next_content_version;
        m_next_content_version = m_next_content_version + 1L;
        return contentVersion;
    }

    AssetVersion getPublishedVersion() {
        return m_published_version;
    }

    void setPublishedVersion(AssetVersion publishedVersion) {
        m_published_version = publishedVersion;
    }

    DecodedAssetCandidate getWaitingCandidate() {
        return m_waiting_candidate;
    }

    void setWaitingCandidate(DecodedAssetCandidate waitingCandidate) {
        m_waiting_candidate = waitingCandidate;
    }

    RenderingFailure getLastFailure() {
        return m_last_failure;
    }

    void setLastFailure(RenderingFailure lastFailure) {
        m_last_failure = lastFailure;
    }

    List<AssetLease> getCandidateDependencyLeases() {
        return m_candidate_dependency_leases;
    }

    Map<Long, List<AssetLease>> getVersionDependencyLeases() {
        return m_version_dependency_leases;
    }

    int getRetainedReferences() {
        return m_retained_references;
    }

    void retainReference() {
        m_retained_references++;
    }

    void releaseReference() {
        if (m_retained_references <= 0) {
            throw new IllegalStateException("Asset reference counter underflow");
        }
        m_retained_references--;
    }

    Map<Long, AssetVersion> getPinnedVersions() {
        return m_pinned_versions;
    }

    Map<Long, Integer> getVersionLeaseCounts() {
        return m_version_lease_counts;
    }

    CancellationToken getLoadCancellation() {
        return m_load_cancellation;
    }

    CancellationToken beginCancellation() {
        m_load_cancellation = new CancellationToken();
        return m_load_cancellation;
    }

    void clearCancellation() {
        m_load_cancellation = null;
    }
}
