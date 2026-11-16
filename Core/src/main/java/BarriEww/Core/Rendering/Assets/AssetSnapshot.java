package BarriEww.Core.Rendering.Assets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Published to one execution after all leases are taken; closed by the frame
 * owner. Readers must not race a close.
 * Immutable asset version set captured for one execution. Pass selection never re-reads the asset
 * manager's latest state.
 */
public final class AssetSnapshot implements AutoCloseable {
    private static final Comparator<AssetVersion> m_version_comparator = Comparator
            .comparing((AssetVersion version) -> version.getReference().getAssetIdentifier()
                    .getNamespace())
            .thenComparing(version -> version.getReference().getAssetIdentifier().getValue());

    private final Map<AssetIdentifier, AssetVersion> m_versions;
    private final List<AssetLease> m_leases;
    private final AssetManager m_owner;
    private boolean m_is_closed;

    AssetSnapshot(Map<AssetIdentifier, AssetVersion> versions, List<AssetLease> leases,
                  AssetManager owner) {
        m_versions = Map.copyOf(Objects.requireNonNull(versions, "versions"));
        m_leases = List.copyOf(Objects.requireNonNull(leases, "leases"));
        m_owner = Objects.requireNonNull(owner, "owner");
    }

    /**
     * @param AssetIdentifier assetIdentifier Exact asset identity
     * @return AssetVersion Selected version of that asset
     * @throws IllegalArgumentException When the asset is not part of this snapshot
     */
    public AssetVersion getVersion(AssetIdentifier assetIdentifier) {
        AssetVersion assetVersion = m_versions.get(assetIdentifier);
        if (assetVersion == null) {
            throw new IllegalArgumentException(
                    "Asset is not part of this snapshot: " + assetIdentifier);
        }
        return assetVersion;
    }

    /**
     * @return List<AssetVersion> Versions sorted by namespace and value
     */
    public List<AssetVersion> getVersions() {
        List<AssetVersion> sortedVersions = new ArrayList<>(m_versions.values());
        sortedVersions.sort(m_version_comparator);
        return List.copyOf(sortedVersions);
    }

    /**
     * @param Collection<AssetIdentifier> assetIdentifiers Assets to test
     * @return boolean Whether every asset has a selected version in this snapshot
     */
    public boolean containsAll(Collection<AssetIdentifier> assetIdentifiers) {
        return m_versions.keySet().containsAll(assetIdentifiers);
    }

    /**
     * @return boolean Whether this snapshot refused further reads
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Releases every lease in reverse dependency order.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        for (int leaseIndex = m_leases.size() - 1; leaseIndex >= 0; leaseIndex--) {
            m_leases.get(leaseIndex).close();
        }
        m_owner.getClass();
    }
}
