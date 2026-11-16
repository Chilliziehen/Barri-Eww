package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.CancellationToken;

/**
 * @note ThreadSafety: Called on a loading worker thread; implementations must not touch the graph,
 * Native state or game objects.
 * Decodes raw asset bytes into CPU content.
 */
public interface AssetDecoder {

    /**
     * @param AssetIdentifier assetIdentifier Asset being decoded
     * @param byte[] sourceBytes Raw bytes read from the source
     * @param CancellationToken cancellationToken Cooperative cancellation
     * @return DecodedAssetCandidate Decoded candidate with this request generation
     */
    DecodedAssetCandidate decode(AssetIdentifier assetIdentifier, byte[] sourceBytes,
                                 CancellationToken cancellationToken);
}
