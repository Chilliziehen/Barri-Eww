package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.CancellationToken;
import java.io.IOException;

/**
 * @note ThreadSafety: Called on a loading worker thread; implementations must not share mutable
 * caches and must check cancellation at chunk boundaries.
 * Reads the raw bytes of one asset. Returned bytes are owned by the caller.
 */
public interface AssetSource {

    /**
     * @param AssetIdentifier assetIdentifier Asset to read
     * @param CancellationToken cancellationToken Cooperative cancellation checked while reading
     * @return byte[] Owned raw bytes
     * @throws IOException When the asset is missing, unreadable or exceeds the byte budget
     */
    byte[] read(AssetIdentifier assetIdentifier, CancellationToken cancellationToken)
            throws IOException;
}
