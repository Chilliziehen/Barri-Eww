package BarriEww.Core.Rendering.Resources;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * How one declared upload delivers its bytes to the target range.
 */
public enum ResourceUploadKind {
    HOST_WRITE,
    BUFFER_COPY,
    BUFFER_IMAGE_COPY
}
