package BarriEww.Core.Rendering.Assets;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Category of one decoded asset. The value never stands in for a resource kind.
 */
public enum AssetType {
    TEXTURE,
    SHADER,
    MATERIAL,
    MESH
}
