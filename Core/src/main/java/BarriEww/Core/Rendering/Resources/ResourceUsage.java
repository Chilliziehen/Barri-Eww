package BarriEww.Core.Rendering.Resources;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Backend-neutral usage a graph resource may declare. The new wire protocol maps these values
 * explicitly; ordinal order is never a protocol value.
 */
public enum ResourceUsage {
    TRANSFER_SOURCE,
    TRANSFER_DESTINATION,
    SAMPLED,
    STORAGE,
    COLOR_ATTACHMENT,
    DEPTH_STENCIL_ATTACHMENT,
    VERTEX,
    INDEX,
    INDIRECT,
    UNIFORM,
    HOST_WRITE,
    PRESENT,
    DEVICE_ADDRESS,
    HOST_READ
}
