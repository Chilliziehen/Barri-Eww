package BarriEww.Core.Rendering.Materials;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Material vocabulary of the render graph. Wire encoding is mapped explicitly by the new protocol;
 * declaration order is never a protocol value.
 */
public enum MaterialTextureReferenceKind {
    ASSET,
    LOGICAL_RESOURCE,
    FRAME_SEMANTIC
}
