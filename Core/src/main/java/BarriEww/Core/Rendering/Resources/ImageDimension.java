package BarriEww.Core.Rendering.Resources;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Declared image dimensionality. It is never inferred from width, height or depth being one.
 */
public enum ImageDimension {
    ONE_DIMENSIONAL,
    TWO_DIMENSIONAL,
    THREE_DIMENSIONAL
}
