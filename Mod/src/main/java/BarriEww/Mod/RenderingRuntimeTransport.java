package BarriEww.Mod;

import BarriEww.Core.Rendering.Foundation.RenderingOperationException;

/**
 * @note ThreadSafety: One instance per host; every call runs on the Minecraft render thread.
 * Native calls the rendering host needs, behind a seam so the host's decision logic is testable
 * without a library or a GPU. The production implementation wraps the 0.2 FFM binding.
 */
public interface RenderingRuntimeTransport extends AutoCloseable {

    /**
     * @note ThreadSafety: Render thread only, once per host.
     * Opens the library, creates the runtime and returns its token.
     *
     * @return long Runtime token; positive
     * @throws RenderingOperationException When the create request is rejected
     */
    long createRuntime() throws RenderingOperationException;

    /**
     * @param long runtimeToken Token returned by {@link #createRuntime()}
     * @throws RenderingOperationException When the attach is rejected
     */
    void attachDevice(long runtimeToken) throws RenderingOperationException;

    /**
     * @note ThreadSafety: Render thread, after {@link #attachDevice(long)}.
     * Reports the device capabilities the attach verified. It is null when the boundary reported
     * none, so a caller must not invent a device description.
     *
     * @return BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities Reported
     *         capabilities, or null when absent
     */
    BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities getDeviceCapabilities();

    /**
     * @param long runtimeToken Token to drain
     * @param long timeoutNanoseconds Bounded wait budget
     * @throws RenderingOperationException When the drain is rejected
     */
    void drainRuntime(long runtimeToken, long timeoutNanoseconds)
            throws RenderingOperationException;

    /**
     * @note ThreadSafety: Render thread, before the frame that uses the token.
     * Registers a host image under a registration token so a BORROWED request resolves to it.
     *
     * @param long runtimeToken Token returned by {@link #createRuntime()}
     * @param long registrationToken Host-owned token the request will carry
     * @param long imageHandle Borrowed host VkImage handle
     * @param int neutralFormat Neutral format code of that image
     * @param int width Image width in texels
     * @param int height Image height in texels
     * @param int initialLayout VkImageLayout the host knows the image is in
     * @throws RenderingOperationException When the boundary rejects the import
     */
    void importExternalImage(long runtimeToken, long registrationToken, long imageHandle,
                             int neutralFormat, int width, int height, int initialLayout)
            throws RenderingOperationException;

    /**
     * @note ThreadSafety: Render thread, after {@link #createRuntime()}.
     * Creates the frame transport of the open runtime.
     *
     * @param long runtimeToken Token returned by {@link #createRuntime()}
     * @return BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport Frame transport
     */
    BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport createFrameTransport(
            long runtimeToken);

    /**
     * @param long runtimeToken Token to destroy
     * @throws RenderingOperationException When the destroy is rejected
     */
    void destroyRuntime(long runtimeToken) throws RenderingOperationException;

    /**
     * @note ThreadSafety: Render thread only; idempotent.
     * Releases the library handle this transport owns.
     */
    @Override
    void close();
}
