package BarriEww.Core.Rendering.Assets;

import java.util.List;

/**
 * @note ThreadSafety: Implementations are immutable after construction; safe to share across
 * threads until their owning snapshot closes.
 * Decoded CPU content of one asset. It owns no device object; declared dependencies are complete
 * asset identities, never "latest" lookups. The interface becomes sealed once every permitted
 * content type, including the material content, exists.
 */
public interface AssetContent {

    /**
     * @return AssetType Category of this content
     */
    AssetType getAssetType();

    /**
     * @return List<AssetIdentifier> Immutable declared dependency identities
     */
    List<AssetIdentifier> getDependencies();
}
