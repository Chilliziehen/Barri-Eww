package BarriEww.Core.Rendering.Bindings;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Binding vocabulary of the render graph. Wire encoding is mapped explicitly by the new protocol;
 * declaration order is never a protocol value.
 */
public enum DescriptorKind {
    UNIFORM_BUFFER,
    STORAGE_BUFFER,
    SAMPLED_IMAGE,
    STORAGE_IMAGE,
    SAMPLER,
    COMBINED_IMAGE_SAMPLER
}
