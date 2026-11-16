package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; published by a loading worker to the coordinator.
 * Outcome of one load attempt. Exactly one of the candidate and the failure is present.
 */
public final class AssetLoadCompletion {
    private final AssetIdentifier m_asset_identifier;
    private final long m_request_generation;
    private final DecodedAssetCandidate m_candidate;
    private final RenderingFailure m_failure;

    /**
     * @param AssetIdentifier assetIdentifier Asset the attempt belongs to
     * @param long requestGeneration Request generation of the attempt; positive
     * @param DecodedAssetCandidate candidate Decoded candidate, or null
     * @param RenderingFailure failure Structured failure, or null
     * @throws IllegalArgumentException When both or neither outcome is present, or the generation
     *         is not positive
     */
    public AssetLoadCompletion(AssetIdentifier assetIdentifier, long requestGeneration,
                               DecodedAssetCandidate candidate, RenderingFailure failure) {
        if (requestGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "requestGeneration must be positive: " + requestGeneration);
        }
        if ((candidate == null) == (failure == null)) {
            throw new IllegalArgumentException(
                    "Exactly one of candidate and failure must be present");
        }
        m_asset_identifier = Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        m_request_generation = requestGeneration;
        m_candidate = candidate;
        m_failure = failure;
    }

    /**
     * @return AssetIdentifier Asset the attempt belongs to
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_asset_identifier;
    }

    /**
     * @return long Request generation of the attempt
     */
    public long getRequestGeneration() {
        return m_request_generation;
    }

    /**
     * @return DecodedAssetCandidate Decoded candidate, or null
     */
    public DecodedAssetCandidate getCandidate() {
        return m_candidate;
    }

    /**
     * @return RenderingFailure Structured failure, or null
     */
    public RenderingFailure getFailure() {
        return m_failure;
    }
}
