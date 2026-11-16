package BarriEww.Core.Rendering.Bindings;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Binding vocabulary of the render graph. Wire encoding is mapped explicitly by the new protocol;
 * declaration order is never a protocol value.
 */
public enum SamplerAddressMode {
    REPEAT,
    MIRRORED_REPEAT,
    CLAMP_TO_EDGE,
    CLAMP_TO_BORDER
}
