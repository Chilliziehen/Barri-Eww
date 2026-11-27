package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Objects;

/**
 * @note ThreadSafety: One executor serves one runtime and runs on the thread that owns it.
 * Drives one frame through the 0.2 boundary: encode realize, realize, encode enqueue, enqueue,
 * submit the ready execution and poll until it is terminal. A terminal non-success state fails with
 * the state it reported; an execution that never leaves the accepted/progressing states inside the
 * poll budget fails as not ready. It never invents receipts, bytes or a completed state.
 */
public final class RenderingFrameExecutor {
    private static final long m_request_byte_capacity = 262144L;
    private static final int m_maximum_section_count = 24;

    private final RenderingFrameTransport m_transport;
    private final long m_runtime_token;
    private final long m_poll_budget_iterations;

    /**
     * @param RenderingFrameTransport transport Native operations of this runtime
     * @param long runtimeToken Runtime the executor drives
     * @param long pollBudgetIterations Bounded poll count before a frame is reported as not ready
     * @throws IllegalArgumentException When a token or the budget is not positive
     */
    public RenderingFrameExecutor(RenderingFrameTransport transport, long runtimeToken,
                                  long pollBudgetIterations) {
        m_transport = Objects.requireNonNull(transport, "transport");
        if (runtimeToken <= 0L) {
            throw new IllegalArgumentException("runtimeToken must be positive: " + runtimeToken);
        }
        if (pollBudgetIterations <= 0L) {
            throw new IllegalArgumentException(
                    "pollBudgetIterations must be positive: " + pollBudgetIterations);
        }
        m_runtime_token = runtimeToken;
        m_poll_budget_iterations = pollBudgetIterations;
    }

    /**
     * @param FramePlan framePlan Plan of the frame
     * @param ResourceRequestBatch requestBatch Physical requirements of the frame
     * @param RenderTaskBatch taskBatch Tasks of the frame
     * @param ReadbackDeclaration readback Explicit readback, or null
     * @return FrameExecutionOutcome Completed frame, with its readback bytes when requested
     * @throws RenderingOperationException When realization, recording, submission or execution fails
     */
    public FrameExecutionOutcome execute(FramePlan framePlan, ResourceRequestBatch requestBatch,
                                         RenderTaskBatch taskBatch,
                                         ReadbackDeclaration readback)
            throws RenderingOperationException {
        return execute(framePlan, requestBatch, taskBatch, readback, null);
    }

    /**
     * @param FramePlan framePlan Plan of the frame
     * @param ResourceRequestBatch requestBatch Physical requirements of the frame
     * @param RenderTaskBatch taskBatch Tasks of the frame
     * @param ReadbackDeclaration readback Explicit readback, or null
     * @param RenderingFrameRequestEncoder.MaterialSectionWriter materialSectionWriter Material
     *        sections to write inside the realize request, or null when the frame has none
     * @return FrameExecutionOutcome Completed frame, with its readback bytes when requested
     * @throws RenderingOperationException When realization, recording, submission or execution fails
     */
    public FrameExecutionOutcome execute(FramePlan framePlan, ResourceRequestBatch requestBatch,
                                         RenderTaskBatch taskBatch,
                                         ReadbackDeclaration readback,
                                         RenderingFrameRequestEncoder.MaterialSectionWriter
                                                 materialSectionWriter)
            throws RenderingOperationException {
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(requestBatch, "requestBatch");
        Objects.requireNonNull(taskBatch, "taskBatch");
        if (!framePlan.getExecutionIdentity().equals(taskBatch.getExecutionIdentity())) {
            throw failure("execute", "plan and task batch belong to different executions", null);
        }
        final long frameTableToken;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeRealize(writer, 1L, framePlan.getExecutionIdentity(),
                    framePlan, requestBatch, materialSectionWriter);
            frameTableToken = m_transport.realizeFrame(m_runtime_token,
                    copyOut(writer.finish()));
        }
        final long ticketToken;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeEnqueue(writer, 2L, framePlan.getExecutionIdentity(),
                    frameTableToken, framePlan, taskBatch, requestBatch.getEntries(), readback);
            ticketToken = m_transport.enqueueFrame(m_runtime_token, copyOut(writer.finish()));
        }
        m_transport.submitReady(m_runtime_token, ticketToken);

        FrameProgress lastProgress = null;
        try {
            for (long pollIndex = 0L; pollIndex < m_poll_budget_iterations; ++pollIndex) {
                lastProgress = m_transport.pollExecution(m_runtime_token, ticketToken, 0L);
                if (lastProgress.isCompleted()) {
                    return new FrameExecutionOutcome(frameTableToken, ticketToken,
                            lastProgress.getLastReceiptSequence(),
                            lastProgress.getReadbackBytes());
                }
                if (lastProgress.isTerminal()) {
                    throw failure("execute", "execution ended in native state "
                            + lastProgress.getNativeState(), null);
                }
            }
            throw failure("execute", "execution did not complete within the poll budget; last state "
                    + (lastProgress == null ? "unknown" : lastProgress.getNativeState()), null);
        } finally {
            /* A frame that is never released keeps its table and ticket in the runtime registry, so
               a long-lived surface exhausts the registry and stops rendering entirely. */
            releaseQuietly(ticketToken, frameTableToken);
        }
    }

    /**
     * @note ThreadSafety: Runs on the thread that owns the runtime, while unwinding one execution.
     * Releases the frame's registry entries even when the frame itself failed; a release failure is
     * contained because it must not replace the frame's own outcome.
     *
     * @param long ticketToken Execution ticket to drop
     * @param long frameTableToken Published frame table to drop
     */
    private void releaseQuietly(long ticketToken, long frameTableToken) {
        try {
            m_transport.releaseExecution(m_runtime_token, ticketToken);
        } catch (RenderingOperationException releaseFailure) {
            return;
        }
        try {
            m_transport.releaseFrameResources(m_runtime_token, frameTableToken);
        } catch (RenderingOperationException releaseFailure) {
            /* The ticket is already gone; nothing else can be dropped here. */
        }
    }

    private static byte[] copyOut(MemorySegment envelope) {
        byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
        for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
            envelopeBytes[byteIndex] = envelope.get(java.lang.foreign.ValueLayout.JAVA_BYTE,
                    byteIndex);
        }
        return envelopeBytes;
    }

    private static RenderingOperationException failure(String operationName, String detail,
                                                        Throwable cause) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INTERNAL_FAILURE, null, 0L, null, operationName, detail, cause));
    }
}
