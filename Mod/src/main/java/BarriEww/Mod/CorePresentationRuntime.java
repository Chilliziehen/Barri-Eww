package BarriEww.Mod;

import BarriEww.Core.Interoperability.NativePresentationRuntime;
import BarriEww.Core.Interoperability.NativePresentationRuntimeException;
import BarriEww.Core.Interoperability.PresentationAcquiredImage;
import BarriEww.Core.Interoperability.PresentationFrameStatus;
import java.util.Objects;

/**
 * @note ThreadSafety: Thread-confined with the owned Core runtime; all calls must be serialized on
 * the creating render thread.
 * Adapts Core presentation operations without remapping semantic statuses or error integers.
 * @warning MemoryOwnership: This adapter exclusively owns and closes the delegated Core runtime;
 * Core owns its Native runtime and borrows the caller's Vulkan bootstrap handles.
 */
public final class CorePresentationRuntime implements PresentationRuntime {
    private final NativePresentationRuntime m_native_presentation_runtime;

    /**
     * @note ThreadSafety: Construction and all delegated use occur on the owning render thread.
     * Creates an exclusive adapter around one open Core presentation runtime.
     *
     * @param NativePresentationRuntime nativePresentationRuntime Exclusively owned Core runtime
     * @warning MemoryOwnership: Ownership of nativePresentationRuntime transfers to this adapter.
     */
    CorePresentationRuntime(NativePresentationRuntime nativePresentationRuntime) {
        m_native_presentation_runtime = Objects.requireNonNull(
            nativePresentationRuntime, "nativePresentationRuntime");
    }

    /**
     * @note ThreadSafety: Thread-confined; call serially on the owning render thread.
     * Delegates allocation-free acquisition and returns the exact Core semantic status.
     *
     * @param int framebufferWidth Current framebuffer width in pixels
     * @param int framebufferHeight Current framebuffer height in pixels
     * @return PresentationFrameStatus Exact Core acquisition status
     * @throws NativePresentationRuntimeException Exact checked Core operation failure
     * @warning MemoryOwnership: Delegation transfers no ownership and retains no new memory.
     */
    @Override
    public PresentationFrameStatus beginFrameStatus(
        int framebufferWidth,
        int framebufferHeight) throws NativePresentationRuntimeException {
        return m_native_presentation_runtime.beginFrameStatus(framebufferWidth, framebufferHeight);
    }

    /**
     * @note ThreadSafety: Thread-confined; call serially on the owning render thread.
     * Delegates allocation-free clear submission and returns the exact Core semantic status.
     *
     * @param float clearRed Clear color red channel in [0, 1]
     * @param float clearGreen Clear color green channel in [0, 1]
     * @param float clearBlue Clear color blue channel in [0, 1]
     * @return PresentationFrameStatus Exact Core submit-and-present status
     * @throws NativePresentationRuntimeException Exact checked Core operation failure
     * @warning MemoryOwnership: Delegation transfers no ownership and retains no new memory.
     */
    @Override
    public PresentationFrameStatus submitAndPresentClearFrame(
        float clearRed,
        float clearGreen,
        float clearBlue) throws NativePresentationRuntimeException {
        return m_native_presentation_runtime.submitAndPresentClearFrame(
            clearRed, clearGreen, clearBlue);
    }

    /**
     * @note ThreadSafety: Thread-confined; call serially on the owning render thread.
     * Delegates the acquired-image report and returns the exact Core value.
     *
     * @return PresentationAcquiredImage Exact Core acquired image value
     * @throws NativePresentationRuntimeException Exact checked Core operation failure
     * @warning MemoryOwnership: The reported handle stays owned by the Native runtime.
     */
    @Override
    public PresentationAcquiredImage acquiredImage() throws NativePresentationRuntimeException {
        return m_native_presentation_runtime.acquiredImage();
    }

    /**
     * @note ThreadSafety: Thread-confined; call serially on the owning render thread.
     * Delegates the rendered-frame present and returns the exact Core semantic status.
     *
     * @param int sourceLayoutValue Layout the external renderer left the image in
     * @return PresentationFrameStatus Exact Core submit-and-present status
     * @throws NativePresentationRuntimeException Exact checked Core operation failure
     * @warning MemoryOwnership: Delegation transfers no ownership and retains no new memory.
     */
    @Override
    public PresentationFrameStatus submitAndPresentRenderedFrame(int sourceLayoutValue)
            throws NativePresentationRuntimeException {
        return m_native_presentation_runtime.submitAndPresentRenderedFrame(sourceLayoutValue);
    }

    /**
     * @note ThreadSafety: Thread-confined; close serially on the owning render thread.
     * Delegates destruction to the exclusively owned Core runtime.
     *
     * @throws NativePresentationRuntimeException Exact checked Core destroy failure
     * @warning MemoryOwnership: Releases the owned Core and Native runtime resources.
     */
    @Override
    public void close() throws NativePresentationRuntimeException {
        m_native_presentation_runtime.close();
    }
}
