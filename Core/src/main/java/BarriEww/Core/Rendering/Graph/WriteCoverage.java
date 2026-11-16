package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical graph vocabulary of the render graph. Wire encoding is mapped explicitly by the new
 * protocol; declaration order is never a protocol value.
 */
public enum WriteCoverage {
    FULL_RANGE,
    PRESERVE_UNWRITTEN,
    NO_DEFINED_CONTENT
}
