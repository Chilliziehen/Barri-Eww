package BarriEww.Mod;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Interoperability.HostColorFrame;
import BarriEww.Core.Rendering.Interoperability.RenderingFrameExecutor;
import BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport;
import java.util.Objects;
import org.slf4j.Logger;

/**
 * @note ThreadSafety: Render-thread-confined; {@link #open()} and {@link #close()} must be
 * serialized on the thread that created it.
 * Owns one rendering runtime generation for one surface: it creates the runtime from the borrowed
 * Minecraft handles, attaches the real device and destroys both again before Minecraft tears the
 * device down. A failed open disables this host permanently and is only logged, matching the
 * presentation coordinator's failure policy: the game never sees our failure as an exception.
 * @warning MemoryOwnership: The transport owns the library handle and the runtime; this host owns
 * only the transport it was given.
 */
public final class RenderingRuntimeHost implements AutoCloseable {
    private final RenderingRuntimeTransport m_transport;
    private final PresentationBootstrapHandles m_bootstrap_handles;
    private final Logger m_logger;
    /** First registration token this host hands out; each import uses a fresh one. */
    public static final long m_first_registration_token = 9001L;

    /** Bounded poll count one frame may use before it is reported as not ready. */
    public static final long m_default_frame_poll_budget_iterations = 10000L;

    private final long m_drain_timeout_nanoseconds;
    private final long m_frame_poll_budget_iterations = m_default_frame_poll_budget_iterations;
    private long m_next_registration_token = m_first_registration_token;
    /* One registration token per borrowed image identity: a swapchain rotates between several
       images per generation, and each of them must keep its own registration. */
    private final java.util.Map<Long, Long> m_registration_tokens_by_image = new java.util.HashMap<>();
    private final java.util.Map<Long, Integer> m_image_extents_by_handle = new java.util.HashMap<>();
    private long m_last_registration_token;
    private BarriEww.Core.Rendering.Foundation.DeviceCapabilities m_device_capabilities;
    private RenderingFrameTransport m_frame_transport;
    private long m_runtime_token;
    private boolean m_is_disabled;
    private boolean m_is_closed;

    /**
     * @param RenderingRuntimeTransport transport Native calls of this host
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed Minecraft handles
     * @param Logger logger Slow-path failure logger
     * @param long drainTimeoutNanoseconds Bounded drain budget at close
     * @throws IllegalArgumentException When the handles are missing
     */
    public RenderingRuntimeHost(RenderingRuntimeTransport transport,
                                PresentationBootstrapHandles bootstrapHandles, Logger logger,
                                long drainTimeoutNanoseconds) {
        m_transport = Objects.requireNonNull(transport, "transport");
        m_bootstrap_handles = Objects.requireNonNull(bootstrapHandles, "bootstrapHandles");
        m_logger = Objects.requireNonNull(logger, "logger");
        if (drainTimeoutNanoseconds <= 0L) {
            throw new IllegalArgumentException(
                    "drainTimeoutNanoseconds must be positive: " + drainTimeoutNanoseconds);
        }
        m_drain_timeout_nanoseconds = drainTimeoutNanoseconds;
    }

    /**
     * @note ThreadSafety: Render thread, once per host.
     * Creates the runtime and attaches the borrowed device. Any failure disables this host, destroys
     * a runtime that was already created and returns false; it never throws.
     *
     * @return boolean Whether the runtime is usable
     */
    public boolean open() {
        if (m_is_closed || m_is_disabled || m_runtime_token != 0L) {
            return m_runtime_token != 0L;
        }
        long createdToken = 0L;
        try {
            createdToken = m_transport.createRuntime();
            if (createdToken <= 0L) {
                throw new RenderingOperationException(new BarriEww.Core.Rendering.Foundation
                        .RenderingFailure(BarriEww.Core.Rendering.Foundation.RenderingErrorCode
                                .INVALID_ARGUMENT, null, 0L, null, "open",
                                "create returned no runtime token", null));
            }
            m_transport.attachDevice(createdToken);
            final BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
                    reportedCapabilities = m_transport.getDeviceCapabilities();
            m_device_capabilities = reportedCapabilities == null
                ? null
                : reportedCapabilities.toDeviceCapabilities();
        } catch (RuntimeException | RenderingOperationException openFailure) {
            m_is_disabled = true;
            m_logger.error("Rendering runtime open failed; this surface stays on vanilla rendering",
                    openFailure);
            if (createdToken != 0L) {
                destroyQuietly(createdToken);
            }
            m_runtime_token = 0L;
            return false;
        }
        m_runtime_token = createdToken;
        m_logger.info("Rendering runtime opened with token 0x{}",
                Long.toHexString(createdToken));
        return true;
    }

    /**
     * @return BarriEww.Core.Rendering.Foundation.DeviceCapabilities The verified device the attach
     *         reported, or null when the boundary reported none
     */
    public BarriEww.Core.Rendering.Foundation.DeviceCapabilities getDeviceCapabilities() {
        return m_device_capabilities;
    }

    /**
     * @note ThreadSafety: Render thread, once per frame at most.
     * Imports the host colour texture as a BORROWED resource under a fresh registration token. The
     * same texture with the same extent is imported once; a recreated texture or a resize gets a new
     * token, because the native side keeps the older registration until the runtime is destroyed.
     *
     * @param MinecraftHostColorTexture hostTexture Captured host texture
     * @return long Registration token the graph should reference, or zero when nothing was imported
     */
    public long importHostColorTexture(MinecraftHostColorTexture hostTexture) {
        if (hostTexture == null) {
            return 0L;
        }
        return importHostImage(hostTexture.vkImageHandle(), hostTexture.neutralFormatCode(),
            hostTexture.width(), hostTexture.height(), hostTexture.declaredLayout());
    }

    /**
     * @note ThreadSafety: Render thread, once per frame at most.
     * Imports a host-owned image as a BORROWED resource under a registration token that is stable
     * for that image identity. The same handle with the same extent keeps its token; a recreated
     * image or a resize gets a new one, because the native side keeps older registrations until the
     * runtime is destroyed.
     *
     * @param long vkImageHandle Borrowed VkImage handle
     * @param int neutralFormatCode Neutral format code the engine can bind
     * @param int width Image width in texels
     * @param int height Image height in texels
     * @param int declaredLayout Layout the image is in when the caller hands it over
     * @return long Registration token the graph should reference, or zero when nothing was imported
     */
    public long importHostImage(long vkImageHandle, int neutralFormatCode, int width, int height,
                                int declaredLayout) {
        if (vkImageHandle == 0L || m_runtime_token <= 0L || m_is_disabled) {
            return 0L;
        }
        final int imageExtent = width * 31 + height;
        final Long existingToken = m_registration_tokens_by_image.get(vkImageHandle);
        final Integer existingExtent = m_image_extents_by_handle.get(vkImageHandle);
        if (existingToken != null && existingExtent != null
            && existingExtent.intValue() == imageExtent) {
            return existingToken;
        }
        final long registrationToken = m_next_registration_token;
        try {
            m_transport.importExternalImage(m_runtime_token, registrationToken, vkImageHandle,
                neutralFormatCode, width, height, declaredLayout);
        } catch (RuntimeException | RenderingOperationException importFailure) {
            m_logger.error("Host image import failed; this image stays unimported",
                importFailure);
            return 0L;
        }
        m_next_registration_token = m_next_registration_token + 1L;
        m_registration_tokens_by_image.put(vkImageHandle, registrationToken);
        m_image_extents_by_handle.put(vkImageHandle, imageExtent);
        m_last_registration_token = registrationToken;
        m_logger.debug("Imported host image 0x{} as registration token {}",
            Long.toHexString(vkImageHandle), registrationToken);
        return registrationToken;
    }

    /**
     * @note ThreadSafety: Render thread, once per frame at most.
     * Executes one prepared host-colour frame through the runtime's own frame transport. A READBACK
     * frame returns the bytes the runtime copied from the host texture; a PRESENTATION frame returns
     * an empty array because the host presents the image itself.
     *
     * @param HostColorFrame frame Prepared frame
     * @return byte[] Readback bytes of that frame, empty for a presentation frame
     * @throws RenderingOperationException When the host has no runtime or the frame fails
     */
    public byte[] executeHostColorFrame(HostColorFrame frame)
            throws RenderingOperationException {
        java.util.Objects.requireNonNull(frame, "frame");
        if (m_runtime_token <= 0L) {
            throw new RenderingOperationException(new BarriEww.Core.Rendering.Foundation
                .RenderingFailure(BarriEww.Core.Rendering.Foundation.RenderingErrorCode
                    .STALE_HANDLE, null, 0L, null, "executeHostColorFrame",
                    "this host has no open runtime", null));
        }
        /* One frame transport per runtime: creating it resolves the native library, so a per-frame
           transport would reopen the library on every frame. */
        if (m_frame_transport == null) {
            m_frame_transport = m_transport.createFrameTransport(m_runtime_token);
        }
        RenderingFrameExecutor executor = new RenderingFrameExecutor(m_frame_transport,
            m_runtime_token, m_frame_poll_budget_iterations);
        return frame.execute(executor);
    }

    /**
     * @note ThreadSafety: Render thread, once per frame at most.
     * Executes one prepared composite frame: the source image is copied into the presentation image
     * and nothing is read back.
     *
     * @param HostCompositeFrame frame Prepared composite frame
     * @return FrameExecutionOutcome Completed frame with no readback bytes
     * @throws RenderingOperationException When the host has no runtime or the frame fails
     */
    public BarriEww.Core.Rendering.Interoperability.FrameExecutionOutcome executeCompositeFrame(
            BarriEww.Core.Rendering.Interoperability.HostCompositeFrame frame)
            throws RenderingOperationException {
        java.util.Objects.requireNonNull(frame, "frame");
        if (m_runtime_token <= 0L) {
            throw new RenderingOperationException(new BarriEww.Core.Rendering.Foundation
                .RenderingFailure(BarriEww.Core.Rendering.Foundation.RenderingErrorCode
                    .STALE_HANDLE, null, 0L, null, "executeCompositeFrame",
                    "this host has no open runtime", null));
        }
        if (m_frame_transport == null) {
            m_frame_transport = m_transport.createFrameTransport(m_runtime_token);
        }
        return frame.execute(new RenderingFrameExecutor(m_frame_transport, m_runtime_token,
            m_frame_poll_budget_iterations));
    }

    /**
     * @return long Registration token of the most recently imported host image, or zero
     */
    public long getImportedRegistrationToken() {
        return m_last_registration_token;
    }

    /**
     * @return long Runtime token, or zero when this host never opened one
     */
    public long getRuntimeToken() {
        return m_runtime_token;
    }

    /**
     * @return boolean Whether this host created a runtime and has not closed it
     */
    public boolean isOpen() {
        return m_runtime_token != 0L;
    }

    /**
     * @return boolean Whether a failure permanently disabled this host
     */
    public boolean isDisabled() {
        return m_is_disabled;
    }

    /**
     * @note ThreadSafety: Render thread; idempotent.
     * Drains, destroys and releases the library. Failures are logged and never rethrown, because a
     * consumed native address must not be retried and the game must continue its own teardown.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        final long tokenToDestroy = m_runtime_token;
        m_runtime_token = 0L;
        final RenderingFrameTransport frameTransport = m_frame_transport;
        m_frame_transport = null;
        if (frameTransport != null) {
            try {
                frameTransport.close();
            } catch (RuntimeException closeFailure) {
                m_logger.error("Rendering frame transport close failed", closeFailure);
            }
        }
        if (tokenToDestroy != 0L) {
            try {
                m_transport.drainRuntime(tokenToDestroy, m_drain_timeout_nanoseconds);
            } catch (RuntimeException | RenderingOperationException drainFailure) {
                m_logger.error("Rendering runtime drain failed before destroy", drainFailure);
            }
            destroyQuietly(tokenToDestroy);
        }
        m_transport.close();
    }

    private void destroyQuietly(long runtimeToken) {
        try {
            m_transport.destroyRuntime(runtimeToken);
        } catch (RuntimeException | RenderingOperationException destroyFailure) {
            m_logger.error("Rendering runtime destroy failed; the native address is consumed",
                    destroyFailure);
        }
    }
}
