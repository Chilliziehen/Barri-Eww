package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Transport calls are confined to the thread that owns the runtime.
 * Native operations one frame needs, behind a seam so the execution driver is testable without a
 * library or a GPU. The production implementation decodes the 0.2 responses and reports every
 * non-success status as a checked failure with the boundary's own detail.
 */
public interface RenderingFrameTransport extends AutoCloseable {

    /**
     * @param long runtimeToken Runtime that owns the frame
     * @param byte[] request Encoded realize request
     * @return long Published frame table token; positive
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When realization fails
     */
    long realizeFrame(long runtimeToken, byte[] request)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @param long runtimeToken Runtime that owns the frame
     * @param byte[] request Encoded enqueue request
     * @return long Accepted execution ticket token; positive
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When recording fails
     */
    long enqueueFrame(long runtimeToken, byte[] request)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @param long runtimeToken Runtime that owns the execution
     * @param long ticketToken Accepted execution ticket
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When submission fails
     */
    void submitReady(long runtimeToken, long ticketToken)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @param long runtimeToken Runtime that owns the execution
     * @param long ticketToken Accepted execution ticket
     * @param long afterReceiptSequence Only receipts after this sequence are required
     * @return FrameProgress Poll snapshot, never null
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When the poll fails
     */
    FrameProgress pollExecution(long runtimeToken, long ticketToken, long afterReceiptSequence)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @note ThreadSafety: Call on the thread that owns the runtime, after the execution is terminal.
     * Drops the execution ticket so the runtime stops holding it.
     *
     * @param long runtimeToken Runtime that owns the execution
     * @param long ticketToken Terminal execution ticket
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When the release fails
     */
    void releaseExecution(long runtimeToken, long ticketToken)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @note ThreadSafety: Call after every use of the frame is over.
     * Drops the published frame table so its backings stop being retained. A frame that is never
     * released exhausts the runtime's registry.
     *
     * @param long runtimeToken Runtime that published the table
     * @param long frameTableToken Token returned by {@link #realizeFrame}
     * @throws BarriEww.Core.Rendering.Foundation.RenderingOperationException When the release fails
     */
    void releaseFrameResources(long runtimeToken, long frameTableToken)
            throws BarriEww.Core.Rendering.Foundation.RenderingOperationException;

    /**
     * @note ThreadSafety: Owner thread; idempotent.
     * Releases anything this transport opened. Narrowing the signature keeps callers free of the
     * checked exception AutoCloseable declares.
     */
    @Override

    default void close() {
    }
}
