package BarriEww.Mod;

import BarriEww.Core.Interoperability.NativeLibraryLoadingException;
import BarriEww.Core.Interoperability.NativePresentationRuntimeException;
import BarriEww.Core.Interoperability.PresentationAcquiredImage;
import BarriEww.Core.Interoperability.PresentationFrameStatus;
import java.util.Objects;
import org.slf4j.Logger;

/**
 * @note ThreadSafety: Render-thread-confined. Configure, frame and close calls must be serialized
 * on one surface's render thread.
 * Owns the presentation runtime and generation transition policy without host implementation types.
 * @warning MemoryOwnership: The coordinator exclusively owns its current PresentationRuntime and
 * closes it before replacement, fallback or coordinator teardown.
 */
public final class PresentationTakeoverCoordinator implements AutoCloseable {
    private static final float m_clear_red = 0.08f;
    private static final float m_clear_green = 0.72f;
    private static final float m_clear_blue = 0.93f;
    private static final int m_frames_in_flight_count = 2;

    private final PresentationRuntimeFactory m_runtime_factory;
    private final Logger m_logger;
    private PresentationRuntime m_runtime;
    private int m_framebuffer_width;
    private int m_framebuffer_height;
    private boolean m_is_taken_over;
    private boolean m_is_frame_open;
    private boolean m_is_frame_rendered;
    private boolean m_requires_reconfiguration;
    private boolean m_is_takeover_permanently_disabled;
    private boolean m_is_generation_fatal;
    private boolean m_is_terminally_intercepting;
    private NativePresentationRuntimeException m_primary_frame_failure;

    /**
     * @note ThreadSafety: Construction and all subsequent use occur on one render thread.
     * Creates one generation coordinator with injected host-neutral creation and failure reporting.
     *
     * @param PresentationRuntimeFactory runtimeFactory Factory for each ready generation
     * @param Logger logger Slow-path checked-failure logger
     * @warning MemoryOwnership: The factory and logger remain caller-owned; created runtimes transfer
     * ownership to this coordinator.
     */
    public PresentationTakeoverCoordinator(
        PresentationRuntimeFactory runtimeFactory,
        Logger logger) {
        m_runtime_factory = Objects.requireNonNull(runtimeFactory, "runtimeFactory");
        m_logger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * @note ThreadSafety: Render-thread-confined and non-reentrant.
     * Drains the preceding runtime, then creates and primes a candidate with one presented color
     * frame before publishing takeover. A false return commits the current configure call to
     * vanilla presentation. If runtime destruction fails, true preserves terminal interception
     * because creating a second swapchain while Native ownership may remain active is unsafe.
     *
     * @param PresentationGenerationInputs inputs Immutable configure inputs, or null when unavailable
     * @return boolean True after successful replacement or while terminal interception must prevent
     * a second swapchain; false when the current configure must proceed with vanilla presentation
     * @warning MemoryOwnership: Closes any preceding runtime before candidate creation. Candidate
     * ownership transfers only after priming; rejection closes it before vanilla presentation.
     */
    public boolean configure(PresentationGenerationInputs inputs) {
        m_is_frame_open = false;
        m_is_frame_rendered = false;
        if (m_is_terminally_intercepting) {
            m_requires_reconfiguration = false;
            return true;
        }

        PresentationRuntime oldRuntime = m_runtime;
        if (oldRuntime != null) {
            try {
                oldRuntime.close();
            } catch (NativePresentationRuntimeException closeFailure) {
                addSuppressedFailure(closeFailure, m_primary_frame_failure);
                m_runtime = null;
                m_is_takeover_permanently_disabled = true;
                m_is_taken_over = true;
                m_requires_reconfiguration = false;
                m_is_terminally_intercepting = true;
                logRuntimeFailure("Presentation runtime generation drain failed", closeFailure);
                return true;
            }
            m_runtime = null;
        }

        m_is_taken_over = false;
        m_requires_reconfiguration = false;
        m_is_generation_fatal = false;
        m_primary_frame_failure = null;

        if (m_is_takeover_permanently_disabled) {
            return false;
        }
        if (inputs == null || !inputs.isReady()) {
            m_is_takeover_permanently_disabled = true;
            return false;
        }

        PresentationRuntime candidateRuntime;
        try {
            candidateRuntime = m_runtime_factory.create(
                inputs.bootstrapHandles(),
                inputs.framebufferWidth(),
                inputs.framebufferHeight(),
                m_frames_in_flight_count);
        } catch (NativeLibraryLoadingException loadingFailure) {
            m_is_takeover_permanently_disabled = true;
            logLoadingFailure("Presentation runtime creation failed", loadingFailure);
            return false;
        } catch (NativePresentationRuntimeException creationFailure) {
            m_is_takeover_permanently_disabled = true;
            logRuntimeFailure("Presentation runtime creation failed", creationFailure);
            return false;
        }

        boolean candidateRequiresReconfiguration = false;
        PresentationFrameStatus beginStatus;
        try {
            beginStatus = candidateRuntime.beginFrameStatus(
                inputs.framebufferWidth(), inputs.framebufferHeight());
        } catch (NativePresentationRuntimeException beginFailure) {
            return rejectCandidateRuntime(
                candidateRuntime, "Presentation candidate acquisition failed", beginFailure);
        }
        if (beginStatus == PresentationFrameStatus.SURFACE_UNAVAILABLE
            || beginStatus == PresentationFrameStatus.RECREATE_REQUIRED) {
            return rejectCandidateRuntime(candidateRuntime, null, null);
        }
        if (beginStatus == PresentationFrameStatus.SUBOPTIMAL) {
            candidateRequiresReconfiguration = true;
        }

        PresentationFrameStatus submitStatus;
        try {
            submitStatus = candidateRuntime.submitAndPresentClearFrame(
                m_clear_red, m_clear_green, m_clear_blue);
        } catch (NativePresentationRuntimeException submitFailure) {
            return rejectCandidateRuntime(
                candidateRuntime, "Presentation candidate submission failed", submitFailure);
        }
        if (submitStatus == PresentationFrameStatus.SURFACE_UNAVAILABLE
            || submitStatus == PresentationFrameStatus.RECREATE_REQUIRED) {
            return rejectCandidateRuntime(candidateRuntime, null, null);
        }
        if (submitStatus == PresentationFrameStatus.SUBOPTIMAL) {
            candidateRequiresReconfiguration = true;
        }

        m_runtime = candidateRuntime;
        m_framebuffer_width = inputs.framebufferWidth();
        m_framebuffer_height = inputs.framebufferHeight();
        m_is_taken_over = true;
        m_requires_reconfiguration = candidateRequiresReconfiguration;
        return true;
    }

    /**
     * @note ThreadSafety: Render-thread-confined hot path; call once before backend frame work.
     * Acquires a frame only for an active healthy takeover and contains checked Core failures.
     * A fatal generation retains its last presented image without making another Native call.
     * @warning MemoryOwnership: Uses reusable runtime-owned storage and transfers no ownership.
     */
    public void beginFrame() {
        if (!m_is_taken_over || m_is_generation_fatal || m_runtime == null) {
            return;
        }

        m_is_frame_open = false;
        m_is_frame_rendered = false;
        try {
            PresentationFrameStatus frameStatus =
                m_runtime.beginFrameStatus(m_framebuffer_width, m_framebuffer_height);
            switch (frameStatus) {
                case SUCCESS -> m_is_frame_open = true;
                case SUBOPTIMAL -> {
                    m_is_frame_open = true;
                    m_requires_reconfiguration = true;
                }
                case SURFACE_UNAVAILABLE, RECREATE_REQUIRED ->
                    m_requires_reconfiguration = true;
            }
        } catch (NativePresentationRuntimeException frameFailure) {
            handleFrameFailure("Presentation frame acquisition failed", frameFailure);
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined hot path; call once after backend frame work.
     * Submits the fixed clear frame only when a healthy takeover acquired an open frame and contains
     * checked Core failures. A fatal generation retains its last presented image without another
     * Native call.
     * @warning MemoryOwnership: Uses reusable runtime-owned storage and transfers no ownership.
     */
    public void presentFrame() {
        if (!m_is_taken_over || m_is_generation_fatal || !m_is_frame_open || m_runtime == null) {
            return;
        }

        try {
            PresentationFrameStatus frameStatus = m_runtime.submitAndPresentClearFrame(
                m_clear_red, m_clear_green, m_clear_blue);
            if (frameStatus != PresentationFrameStatus.SUCCESS) {
                m_requires_reconfiguration = true;
            }
        } catch (NativePresentationRuntimeException frameFailure) {
            handleFrameFailure("Presentation frame submission failed", frameFailure);
        } finally {
            m_is_frame_open = false;
            m_is_frame_rendered = false;
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined hot path; call once after backend frame work.
     * Transitions the acquired image out of the declared layout and presents it, for a frame another
     * renderer already wrote. It is ignored unless a healthy takeover holds an open frame, and it
     * contains checked Core failures exactly like {@link #presentFrame()}.
     *
     * @param int sourceLayoutValue Layout the external renderer left the acquired image in
     * @warning MemoryOwnership: Uses reusable runtime-owned storage and transfers no ownership.
     */
    public void presentRenderedFrame(int sourceLayoutValue) {
        if (!m_is_taken_over || m_is_generation_fatal || !m_is_frame_open || m_runtime == null) {
            return;
        }

        try {
            PresentationFrameStatus frameStatus =
                m_runtime.submitAndPresentRenderedFrame(sourceLayoutValue);
            if (frameStatus != PresentationFrameStatus.SUCCESS) {
                m_requires_reconfiguration = true;
            }
        } catch (NativePresentationRuntimeException frameFailure) {
            handleFrameFailure("Presentation rendered-frame submission failed", frameFailure);
        } finally {
            m_is_frame_open = false;
            m_is_frame_rendered = false;
        }
    }

    /** Returns whether backend methods must remain intercepted for the current generation. */
    public boolean isTakenOver() {
        return m_is_taken_over;
    }

    /**
     * @note ThreadSafety: Render-thread-confined hot path; call once inside the acquired frame.
     * Reports the swapchain image of the open frame so another renderer can write it, and contains
     * checked Core failures by degrading this generation.
     *
     * @return PresentationAcquiredImage Acquired image value, or null when nothing is available
     * @warning MemoryOwnership: The reported handle stays owned by the Native presentation runtime.
     */
    public PresentationAcquiredImage acquiredFrameImage() {
        if (!m_is_taken_over || m_is_generation_fatal || !m_is_frame_open || m_runtime == null) {
            return null;
        }
        try {
            return m_runtime.acquiredImage();
        } catch (NativePresentationRuntimeException frameFailure) {
            handleFrameFailure("Presentation acquired-image report failed", frameFailure);
            return null;
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined hot path; call after the acquired image was written.
     * Marks the open frame as externally rendered, so presentation transitions it instead of
     * clearing it. It is ignored when no healthy frame is open.
     * @warning MemoryOwnership: Records one flag and transfers no ownership.
     */
    public void markFrameRendered() {
        if (!m_is_taken_over || m_is_generation_fatal || !m_is_frame_open || m_runtime == null) {
            return;
        }
        m_is_frame_rendered = true;
    }

    /** Returns whether the open frame's image was written by another renderer. */
    public boolean hasRenderedFrame() {
        return m_is_frame_open && m_is_frame_rendered;
    }

    /** Returns whether the host should schedule a configure transition. */
    public boolean requiresReconfiguration() {
        return m_requires_reconfiguration;
    }

    /**
     * @note ThreadSafety: Render-thread-confined; call serially during surface teardown.
     * Consumes the owned runtime and clears interception state before its sole close attempt.
     *
     * @throws NativePresentationRuntimeException When Core reports a destroy failure
     * @warning MemoryOwnership: The Native destroy boundary consumes the runtime address regardless
     * of reported outcome, so this coordinator drops the runtime before close and never retries it.
     */
    @Override
    public void close() throws NativePresentationRuntimeException {
        PresentationRuntime runtime = m_runtime;
        NativePresentationRuntimeException primaryFrameFailure = m_primary_frame_failure;
        m_runtime = null;
        m_is_taken_over = false;
        m_is_frame_open = false;
        m_is_frame_rendered = false;
        m_requires_reconfiguration = false;
        m_is_generation_fatal = false;
        m_is_terminally_intercepting = false;
        m_primary_frame_failure = null;
        if (runtime != null) {
            try {
                runtime.close();
            } catch (NativePresentationRuntimeException closeFailure) {
                addSuppressedFailure(closeFailure, primaryFrameFailure);
                throw closeFailure;
            }
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined slow failure path.
     * Records the first checked frame failure, marks the generation fatal without further Native
     * calls and delays vanilla fallback until configure can drain the retained runtime.
     *
     * @param String message Failure operation context
     * @param NativePresentationRuntimeException frameFailure Primary checked Core failure
     * @warning MemoryOwnership: Retains the owned runtime until configure or explicit close.
     */
    private void handleFrameFailure(
        String message,
        NativePresentationRuntimeException frameFailure) {
        m_is_frame_open = false;
        m_is_frame_rendered = false;
        m_requires_reconfiguration = true;
        m_is_takeover_permanently_disabled = true;
        m_is_generation_fatal = true;
        if (m_primary_frame_failure == null) {
            m_primary_frame_failure = frameFailure;
            logRuntimeFailure(message, frameFailure);
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined configure slow path.
     * Closes an uncommitted candidate and either permits vanilla configure or preserves terminal
     * interception when candidate destruction is uncertain.
     *
     * @param PresentationRuntime candidateRuntime Uncommitted candidate runtime to close
     * @param String failureMessage Prime operation context, or null for an ordinary status rejection
     * @param NativePresentationRuntimeException primeFailure Checked prime failure, or null
     * @return boolean False after successful candidate close; true for terminal interception
     * @warning MemoryOwnership: Releases candidate ownership before false; a close failure leaves
     * Native ownership uncertain and therefore prevents vanilla swapchain creation.
     */
    private boolean rejectCandidateRuntime(
        PresentationRuntime candidateRuntime,
        String failureMessage,
        NativePresentationRuntimeException primeFailure) {
        m_is_takeover_permanently_disabled = true;
        try {
            candidateRuntime.close();
        } catch (NativePresentationRuntimeException closeFailure) {
            addSuppressedFailure(closeFailure, primeFailure);
            m_runtime = null;
            m_is_taken_over = true;
            m_requires_reconfiguration = false;
            m_is_terminally_intercepting = true;
            logRuntimeFailure("Presentation candidate destruction failed", closeFailure);
            return true;
        }
        if (primeFailure != null) {
            logRuntimeFailure(failureMessage, primeFailure);
        }
        return false;
    }

    /**
     * Attaches distinct failure context once so repeated destroy attempts do not duplicate it.
     *
     * @param NativePresentationRuntimeException primaryFailure Failure propagated to the caller
     * @param NativePresentationRuntimeException contextualFailure Earlier related failure, or null
     */
    private static void addSuppressedFailure(
        NativePresentationRuntimeException primaryFailure,
        NativePresentationRuntimeException contextualFailure) {
        if (contextualFailure == null || contextualFailure == primaryFailure) {
            return;
        }
        for (Throwable suppressedFailure : primaryFailure.getSuppressed()) {
            if (suppressedFailure == contextualFailure) {
                return;
            }
        }
        primaryFailure.addSuppressed(contextualFailure);
    }

    /**
     * @note ThreadSafety: Render-thread-confined slow failure path; logger synchronization is
     * delegated to the injected SLF4J implementation.
     * Reports complete Core runtime context on a slow failure path.
     *
     * @param String message Failure operation context
     * @param NativePresentationRuntimeException failure Checked Core runtime failure
     * @warning MemoryOwnership: Logging observes but does not retain or own the checked failure.
     */
    private void logRuntimeFailure(
        String message,
        NativePresentationRuntimeException failure) {
        m_logger.error(
            message + "; Native symbol='" + failure.nativeSymbolName()
                + "', operation result=" + failure.operationResultCode()
                + ", Vulkan result=" + failure.vulkanResult(),
            failure);
    }

    /**
     * @note ThreadSafety: Render-thread-confined slow failure path; logger synchronization is
     * delegated to the injected SLF4J implementation.
     * Reports complete Core library-loading context on a slow failure path.
     *
     * @param String message Failure operation context
     * @param NativeLibraryLoadingException failure Checked Core loading failure
     * @warning MemoryOwnership: Logging observes but does not retain or own the checked failure.
     */
    private void logLoadingFailure(
        String message,
        NativeLibraryLoadingException failure) {
        m_logger.error(
            message + "; Native library='" + failure.nativeLibraryPath()
                + "', Native symbol='" + failure.nativeSymbolName() + "'",
            failure);
    }
}
