package BarriEww.Core.Rendering.Execution;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; one configuration per host generation.
 * Complete presentation contract of one host attachment generation. Extent, formats, encodings and
 * alpha sources cannot be changed afterwards; any change needs a new generation.
 */
public final class PresentationConfiguration {
    private final long m_surface_handle;
    private final long m_host_image_registration_identifier;
    private final long m_host_generation;
    private final int m_framebuffer_width;
    private final int m_framebuffer_height;
    private final int m_host_format;
    private final int m_requested_surface_format;
    private final int m_frames_in_flight;
    private final PresentationMode m_mode;
    private final PresentationMode m_fallback_mode;
    private final String m_graph_output_name;
    private final float m_clear_red;
    private final float m_clear_green;
    private final float m_clear_blue;
    private final float m_clear_alpha;
    private final PresentationColorEncoding m_world_color_encoding;
    private final PresentationColorEncoding m_host_color_encoding;
    private final PresentationColorEncoding m_output_color_encoding;
    private final PresentationAlphaMode m_host_alpha_mode;
    private final PresentationCompositionPolicy m_composition_policy;
    private final PresentationHostContentKind m_host_content_kind;

    /**
     * @param long surfaceHandle Borrowed surface bit pattern; must not be zero
     * @param long hostImageRegistrationIdentifier Host image registration, or zero for clear only
     * @param long hostGeneration Complete host attachment contract generation
     * @param int framebufferWidth Framebuffer width; positive
     * @param int framebufferHeight Framebuffer height; positive
     * @param int hostFormat Neutral host image format code
     * @param int requestedSurfaceFormat Neutral surface format code
     * @param int framesInFlight Frames in flight; positive
     * @param PresentationMode mode Presentation mode
     * @param PresentationMode fallbackMode Declared fallback, CLEAR or HOST_COPY only
     * @param String graphOutputName World output name, required for overlay composition
     * @param float clearRed Clear red; finite
     * @param float clearGreen Clear green; finite
     * @param float clearBlue Clear blue; finite
     * @param float clearAlpha Clear alpha; finite
     * @param PresentationColorEncoding worldColorEncoding World image encoding
     * @param PresentationColorEncoding hostColorEncoding Host image encoding
     * @param PresentationColorEncoding outputColorEncoding Encoded output
     * @param PresentationAlphaMode hostAlphaMode Host alpha source
     * @param PresentationCompositionPolicy compositionPolicy Composition rule
     * @param PresentationHostContentKind hostContentKind Host content kind
     * @throws IllegalArgumentException When a field or combination is invalid
     */
    public PresentationConfiguration(long surfaceHandle,
                                     long hostImageRegistrationIdentifier,
                                     long hostGeneration, int framebufferWidth,
                                     int framebufferHeight, int hostFormat,
                                     int requestedSurfaceFormat, int framesInFlight,
                                     PresentationMode mode, PresentationMode fallbackMode,
                                     String graphOutputName, float clearRed, float clearGreen,
                                     float clearBlue, float clearAlpha,
                                     PresentationColorEncoding worldColorEncoding,
                                     PresentationColorEncoding hostColorEncoding,
                                     PresentationColorEncoding outputColorEncoding,
                                     PresentationAlphaMode hostAlphaMode,
                                     PresentationCompositionPolicy compositionPolicy,
                                     PresentationHostContentKind hostContentKind) {
        if (surfaceHandle == 0L) {
            throw new IllegalArgumentException("surfaceHandle must not be zero");
        }
        if (hostGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "hostGeneration must be positive: " + hostGeneration);
        }
        if (framebufferWidth <= 0 || framebufferHeight <= 0 || framesInFlight <= 0) {
            throw new IllegalArgumentException("Presentation extents and frames in flight must be"
                    + " positive");
        }
        if (!Float.isFinite(clearRed) || !Float.isFinite(clearGreen) || !Float.isFinite(clearBlue)
                || !Float.isFinite(clearAlpha)) {
            throw new IllegalArgumentException("Clear values must be finite");
        }
        PresentationMode checkedMode = Objects.requireNonNull(mode, "mode");
        PresentationMode checkedFallbackMode = Objects.requireNonNull(fallbackMode,
                "fallbackMode");
        if (checkedFallbackMode != PresentationMode.CLEAR
                && checkedFallbackMode != PresentationMode.HOST_COPY) {
            throw new IllegalArgumentException("fallbackMode must be CLEAR or HOST_COPY");
        }
        if (checkedMode != PresentationMode.CLEAR && hostImageRegistrationIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Modes other than CLEAR need a host image registration identity");
        }
        if (hostImageRegistrationIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "hostImageRegistrationIdentifier must not be negative");
        }
        PresentationColorEncoding checkedWorldEncoding = Objects.requireNonNull(
                worldColorEncoding, "worldColorEncoding");
        PresentationColorEncoding checkedHostEncoding = Objects.requireNonNull(hostColorEncoding,
                "hostColorEncoding");
        PresentationAlphaMode checkedHostAlphaMode = Objects.requireNonNull(hostAlphaMode,
                "hostAlphaMode");
        String checkedGraphOutputName = graphOutputName == null ? "" : graphOutputName;
        if (checkedMode == PresentationMode.WORLD_WITH_HOST_OVERLAY) {
            if (hostContentKind != PresentationHostContentKind.GUI_ONLY) {
                throw new IllegalArgumentException(
                        "Overlay composition needs GUI_ONLY host content");
            }
            if (checkedWorldEncoding == PresentationColorEncoding.UNKNOWN
                    || checkedHostEncoding == PresentationColorEncoding.UNKNOWN
                    || checkedHostAlphaMode == PresentationAlphaMode.UNKNOWN) {
                throw new IllegalArgumentException(
                        "Overlay composition needs known encodings and alpha mode");
            }
            if (checkedGraphOutputName.isBlank()) {
                throw new IllegalArgumentException(
                        "Overlay composition needs the exact world graph output name");
            }
        }
        m_surface_handle = surfaceHandle;
        m_host_image_registration_identifier = hostImageRegistrationIdentifier;
        m_host_generation = hostGeneration;
        m_framebuffer_width = framebufferWidth;
        m_framebuffer_height = framebufferHeight;
        m_host_format = hostFormat;
        m_requested_surface_format = requestedSurfaceFormat;
        m_frames_in_flight = framesInFlight;
        m_mode = checkedMode;
        m_fallback_mode = checkedFallbackMode;
        m_graph_output_name = checkedGraphOutputName;
        m_clear_red = clearRed;
        m_clear_green = clearGreen;
        m_clear_blue = clearBlue;
        m_clear_alpha = clearAlpha;
        m_world_color_encoding = checkedWorldEncoding;
        m_host_color_encoding = checkedHostEncoding;
        m_output_color_encoding = Objects.requireNonNull(outputColorEncoding,
                "outputColorEncoding");
        m_host_alpha_mode = checkedHostAlphaMode;
        m_composition_policy = Objects.requireNonNull(compositionPolicy, "compositionPolicy");
        m_host_content_kind = Objects.requireNonNull(hostContentKind, "hostContentKind");
    }

    /**
     * @return long Borrowed surface bit pattern
     */
    public long getSurfaceHandle() {
        return m_surface_handle;
    }

    /**
     * @return long Host image registration identity
     */
    public long getHostImageRegistrationIdentifier() {
        return m_host_image_registration_identifier;
    }

    /**
     * @return long Complete host attachment generation
     */
    public long getHostGeneration() {
        return m_host_generation;
    }

    /**
     * @return int Framebuffer width
     */
    public int getFramebufferWidth() {
        return m_framebuffer_width;
    }

    /**
     * @return int Framebuffer height
     */
    public int getFramebufferHeight() {
        return m_framebuffer_height;
    }

    /**
     * @return int Neutral host image format code
     */
    public int getHostFormat() {
        return m_host_format;
    }

    /**
     * @return int Neutral surface format code
     */
    public int getRequestedSurfaceFormat() {
        return m_requested_surface_format;
    }

    /**
     * @return int Frames in flight
     */
    public int getFramesInFlight() {
        return m_frames_in_flight;
    }

    /**
     * @return PresentationMode Presentation mode
     */
    public PresentationMode getMode() {
        return m_mode;
    }

    /**
     * @return PresentationMode Declared fallback mode
     */
    public PresentationMode getFallbackMode() {
        return m_fallback_mode;
    }

    /**
     * @return String World output name; empty when not required
     */
    public String getGraphOutputName() {
        return m_graph_output_name;
    }

    /**
     * @return float Clear red
     */
    public float getClearRed() {
        return m_clear_red;
    }

    /**
     * @return float Clear green
     */
    public float getClearGreen() {
        return m_clear_green;
    }

    /**
     * @return float Clear blue
     */
    public float getClearBlue() {
        return m_clear_blue;
    }

    /**
     * @return float Clear alpha
     */
    public float getClearAlpha() {
        return m_clear_alpha;
    }

    /**
     * @return PresentationColorEncoding World image encoding
     */
    public PresentationColorEncoding getWorldColorEncoding() {
        return m_world_color_encoding;
    }

    /**
     * @return PresentationColorEncoding Host image encoding
     */
    public PresentationColorEncoding getHostColorEncoding() {
        return m_host_color_encoding;
    }

    /**
     * @return PresentationColorEncoding Encoded output
     */
    public PresentationColorEncoding getOutputColorEncoding() {
        return m_output_color_encoding;
    }

    /**
     * @return PresentationAlphaMode Host alpha source
     */
    public PresentationAlphaMode getHostAlphaMode() {
        return m_host_alpha_mode;
    }

    /**
     * @return PresentationCompositionPolicy Composition rule
     */
    public PresentationCompositionPolicy getCompositionPolicy() {
        return m_composition_policy;
    }

    /**
     * @return PresentationHostContentKind Host content kind
     */
    public PresentationHostContentKind getHostContentKind() {
        return m_host_content_kind;
    }
}
