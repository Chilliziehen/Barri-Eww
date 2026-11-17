package BarriEww.Core.Rendering.Scene;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Kind of one scene light. Wire encoding is mapped explicitly; ordinal order is never a value.
 */
public enum LightKind {
    DIRECTIONAL,
    POINT,
    SPOT
}
