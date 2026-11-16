package BarriEww.Core.Rendering.Graph;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Logical graph vocabulary of the render graph. Wire encoding is mapped explicitly by the new
 * protocol; declaration order is never a protocol value.
 */
public enum PassExecutionDomain {
    GRAPHICS,
    COMPUTE,
    TRANSFER
}
