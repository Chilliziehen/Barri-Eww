package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable enum constant; safe to share across threads.
 * Image aspect addressed by an image subresource range. Masks are explicit so depth/stencil can be
 * expressed together without inventing a combined aspect constant.
 */
public enum ImageAspect {
    COLOR(1),
    DEPTH(2),
    STENCIL(4);

    private final int m_aspect_mask;

    ImageAspect(int aspectMask) {
        m_aspect_mask = aspectMask;
    }

    /**
     * @return int Single-bit mask of this aspect
     */
    public int getAspectMask() {
        return m_aspect_mask;
    }
}
