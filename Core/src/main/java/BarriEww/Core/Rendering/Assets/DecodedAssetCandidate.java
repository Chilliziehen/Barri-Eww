package BarriEww.Core.Rendering.Assets;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to hand from the loading worker to the coordinator.
 * One decoded asset candidate produced by a worker. The generation rejects late completions.
 */
public final class DecodedAssetCandidate {
    private final AssetIdentifier m_asset_identifier;
    private final AssetContent m_content;
    private final long m_request_generation;

    /**
     * @param AssetIdentifier assetIdentifier Asset the candidate belongs to
     * @param AssetContent content Decoded content
     * @param long requestGeneration Request generation that produced it; positive
     * @throws IllegalArgumentException When the generation is not positive
     */
    public DecodedAssetCandidate(AssetIdentifier assetIdentifier, AssetContent content,
                                 long requestGeneration) {
        if (requestGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "requestGeneration must be positive: " + requestGeneration);
        }
        m_asset_identifier = Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        m_content = Objects.requireNonNull(content, "content");
        m_request_generation = requestGeneration;
    }

    /**
     * @return AssetIdentifier Asset the candidate belongs to
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_asset_identifier;
    }

    /**
     * @return AssetContent Decoded content
     */
    public AssetContent getContent() {
        return m_content;
    }

    /**
     * @return long Request generation that produced it
     */
    public long getRequestGeneration() {
        return m_request_generation;
    }
}
