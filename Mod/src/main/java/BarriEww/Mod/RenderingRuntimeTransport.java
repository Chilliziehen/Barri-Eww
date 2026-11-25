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
     * @param long runtimeToken Token to drain
     * @param long timeoutNanoseconds Bounded wait budget
     * @throws RenderingOperationException When the drain is rejected
     */
    void drainRuntime(long runtimeToken, long timeoutNanoseconds)
            throws RenderingOperationException;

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
