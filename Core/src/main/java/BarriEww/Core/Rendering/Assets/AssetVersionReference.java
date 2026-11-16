package BarriEww.Core.Rendering.Assets;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Exact asset content version. Physical backing generations never substitute for it.
 */
public final class AssetVersionReference {
    private final AssetIdentifier m_asset_identifier;
    private final long m_content_version;

    /**
     * @param AssetIdentifier assetIdentifier Stable asset identity
     * @param long contentVersion Published content version; positive
     * @throws IllegalArgumentException When the content version is not positive
     */
    public AssetVersionReference(AssetIdentifier assetIdentifier, long contentVersion) {
        if (contentVersion <= 0L) {
            throw new IllegalArgumentException(
                    "contentVersion must be positive: " + contentVersion);
        }
        m_asset_identifier = Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        m_content_version = contentVersion;
    }

    /**
     * @return AssetIdentifier Stable asset identity
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_asset_identifier;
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
        if (!(other instanceof AssetVersionReference otherReference)) {
            return false;
        }
        return m_content_version == otherReference.m_content_version
                && m_asset_identifier.equals(otherReference.m_asset_identifier);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_asset_identifier, m_content_version);
    }

    @Override
    public String toString() {
        return "AssetVersionReference[" + m_asset_identifier + ", content="
                + m_content_version + "]";
    }
}
