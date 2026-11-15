package BarriEww.Mod;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;

/**
 * @note ThreadSafety: Immutable value; safe to publish once its borrowed handles are stable.
 * Carries all host-neutral readiness and extent data needed for one configure generation.
 * @warning MemoryOwnership: Bootstrap handle values are borrowed; this value owns no Vulkan object.
 *
 */
public final class PresentationGenerationInputs {
    private final PresentationBootstrapHandles m_bootstrap_handles;
    private final int m_framebuffer_width;
    private final int m_framebuffer_height;
    private final boolean m_is_native_library_ready;
    private final boolean m_is_host_color_texture_ready;

    /**
     * @param PresentationBootstrapHandles bootstrapHandles Validated borrowed handles, or null if absent
     * @param int framebufferWidth Framebuffer width in pixels
     * @param int framebufferHeight Framebuffer height in pixels
     * @param boolean isNativeLibraryReady Whether Native library extraction completed successfully
     * @param boolean isHostColorTextureReady Whether the host color texture is ready for interception
     */
    public PresentationGenerationInputs(PresentationBootstrapHandles bootstrapHandles,
                                        int framebufferWidth, int framebufferHeight,
                                        boolean isNativeLibraryReady,
                                        boolean isHostColorTextureReady) {
        m_bootstrap_handles = bootstrapHandles;
        m_framebuffer_width = framebufferWidth;
        m_framebuffer_height = framebufferHeight;
        m_is_native_library_ready = isNativeLibraryReady;
        m_is_host_color_texture_ready = isHostColorTextureReady;
    }

    public PresentationBootstrapHandles bootstrapHandles() {
        return m_bootstrap_handles;
    }

    public int framebufferWidth() {
        return m_framebuffer_width;
    }

    public int framebufferHeight() {
        return m_framebuffer_height;
    }

    public boolean isNativeLibraryReady() {
        return m_is_native_library_ready;
    }

    public boolean isHostColorTextureReady() {
        return m_is_host_color_texture_ready;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationGenerationInputs otherValue)) {
            return false;
        }
        return java.util.Objects.equals(m_bootstrap_handles, otherValue.m_bootstrap_handles) && java.util.Objects.equals(m_framebuffer_width, otherValue.m_framebuffer_width) && java.util.Objects.equals(m_framebuffer_height, otherValue.m_framebuffer_height) && java.util.Objects.equals(m_is_native_library_ready, otherValue.m_is_native_library_ready) && java.util.Objects.equals(m_is_host_color_texture_ready, otherValue.m_is_host_color_texture_ready);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_bootstrap_handles, m_framebuffer_width, m_framebuffer_height, m_is_native_library_ready, m_is_host_color_texture_ready);
    }

    @Override
    public String toString() {
        return "PresentationGenerationInputs[" + "bootstrapHandles=" + m_bootstrap_handles + ", " + "framebufferWidth=" + m_framebuffer_width + ", " + "framebufferHeight=" + m_framebuffer_height + ", " + "isNativeLibraryReady=" + m_is_native_library_ready + ", " + "isHostColorTextureReady=" + m_is_host_color_texture_ready + "]";
    }


    /** Returns whether every configure prerequisite is valid without throwing. */
    public boolean isReady() {
        return m_bootstrap_handles != null
            && m_framebuffer_width > 0
            && m_framebuffer_height > 0
            && m_is_native_library_ready
            && m_is_host_color_texture_ready;
    }
}
