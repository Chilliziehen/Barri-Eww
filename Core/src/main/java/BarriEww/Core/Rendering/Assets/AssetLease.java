package BarriEww.Core.Rendering.Assets;

import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: One lease belongs to one execution; closing it twice releases once.
 * Holds one asset long-term reference or one pinned version. A pending lease never silently
 * switches to the latest version; the caller requests again on the next Prepare.
 */
public final class AssetLease implements AutoCloseable {
    private final AssetManager m_owner;
    private final AssetIdentifier m_identifier;
    private final long m_requested_generation;
    private final AssetVersion m_selected_version;
    private boolean m_is_closed;

    AssetLease(AssetManager owner, AssetIdentifier identifier, long requestedGeneration,
               AssetVersion selectedVersion) {
        m_owner = Objects.requireNonNull(owner, "owner");
        m_identifier = Objects.requireNonNull(identifier, "identifier");
        if (requestedGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "requestedGeneration must be positive: " + requestedGeneration);
        }
        m_requested_generation = requestedGeneration;
        m_selected_version = selectedVersion;
    }

    /**
     * @return Optional<AssetVersion> Selected version, empty while the asset is still loading
     */
    public Optional<AssetVersion> getVersion() {
        return Optional.ofNullable(m_selected_version);
    }

    /**
     * @return AssetIdentifier Asset this lease addresses
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_identifier;
    }

    /**
     * @return long Request generation this lease was created for
     */
    public long getRequestedGeneration() {
        return m_requested_generation;
    }

    /**
     * @return boolean Whether this lease still holds its reference
     */
    public boolean isOpen() {
        return !m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Releases the reference or pin exactly once.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_owner.release(this);
    }

    AssetVersion selectedVersion() {
        return m_selected_version;
    }

    AssetManager owner() {
        return m_owner;
    }
}
