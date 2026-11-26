package BarriEww.Mod;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Interoperability.PresentationAcquiredImage;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Interoperability.HostColorFrame;
import org.lwjgl.vulkan.VK10;

/**
 * @note ThreadSafety: Render-thread-confined; one static call per frame.
 * Renders the engine's presentation output straight into the swapchain image the presentation
 * runtime acquired, replacing the old "render elsewhere, read the bytes back" probe. The class is
 * deliberately free of mixin and host types so the whole decision stays unit-testable.
 */
public final class SwapchainPresentationFrame {
    /** Name of the single presentation output this frame declares. */
    public static final String m_output_name = "swapchain.color";
    /** Stable graph identity of every takeover presentation frame. */
    public static final long m_graph_identifier = 7201L;
    /** Revision of that graph definition. */
    public static final long m_definition_revision = 1L;
    /** Frame table identity the resource view publishes. */
    public static final long m_frame_table_identifier = 1L;
    /** Colour written into the acquired image; visible when nothing else drew into it. */
    public static final double[] m_clear_color = {0.05, 0.10, 0.20, 1.0};

    private SwapchainPresentationFrame() {
    }

    /**
     * @note ThreadSafety: Render thread, inside the frame between acquisition and presentation.
     * Imports the acquired swapchain image, prepares the presentation frame over it and executes
     * that frame through the host's runtime. The caller must present the image afterwards.
     *
     * @param RenderingRuntimeHost host Open host that owns the rendering runtime
     * @param PresentationAcquiredImage acquiredImage Image the presentation runtime acquired
     * @param long executionSequence Monotonic execution sequence of this surface
     * @return boolean True when the frame was rendered into the acquired image
     * @warning MemoryOwnership: The imported handle stays owned by the presentation runtime.
     */
    public static boolean render(RenderingRuntimeHost host, PresentationAcquiredImage acquiredImage,
                          long executionSequence) {
        if (host == null || acquiredImage == null || !acquiredImage.isPresent()
            || acquiredImage.width() <= 0 || acquiredImage.height() <= 0) {
            return false;
        }
        final DeviceCapabilities capabilities = host.getDeviceCapabilities();
        if (capabilities == null) {
            /* Without a verified device the compiler has nothing to check the frame against, so the
               caller keeps the pre-existing path instead of guessing limits. */
            return false;
        }
        final CommandStreamImageFormat imageFormat;
        try {
            imageFormat = CommandStreamImageFormat.fromRawImageFormatValue(
                acquiredImage.formatValue());
        } catch (IllegalArgumentException unknownFormat) {
            return false;
        }
        final long registrationToken = host.importHostImage(acquiredImage.imageHandle(),
            acquiredImage.formatValue(), acquiredImage.width(), acquiredImage.height(),
            VK10.VK_IMAGE_LAYOUT_UNDEFINED);
        if (registrationToken <= 0L) {
            return false;
        }
        try {
            final HostColorFrame frame = HostColorFrame.preparePresentation(m_graph_identifier,
                m_definition_revision,
                new ExecutionIdentity(m_graph_identifier, m_definition_revision,
                    executionSequence, 0L),
                imageFormat, acquiredImage.width(), acquiredImage.height(), m_clear_color,
                m_output_name, registrationToken, capabilities,
                RenderingLimits.createDevelopmentDefaults(), m_frame_table_identifier);
            host.executeHostColorFrame(frame);
            return true;
        } catch (RenderingOperationException frameFailure) {
            return false;
        }
    }

    /**
     * @return int Layout the rendered image is left in, the value to present from
     */
    public static int presentedSourceLayout() {
        return VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
    }
}
