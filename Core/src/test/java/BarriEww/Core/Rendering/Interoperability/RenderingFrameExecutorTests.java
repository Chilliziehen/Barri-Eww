package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.ClearGraphConfiguration;
import BarriEww.Core.Rendering.Scene.ClearPassHelper;
import BarriEww.Core.Rendering.Scene.RenderingGraphFactory;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Drives the frame executor against a fake transport and checks the encoded requests. */
class RenderingFrameExecutorTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(1301L, 1L, 1L, 0L);
    private static final int m_width = 16;
    private static final int m_height = 16;
    private static final long m_readback_byte_count = (long) m_width * m_height * 4L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    /** One prepared clear frame: plan, request batch and scope-only task batch. */
    private static final class PreparedFrame {
        private FramePlan m_plan;
        private ResourceRequestBatch m_requests;
        private RenderTaskBatch m_tasks;
        private ResourceHandle m_color_handle;
        private long m_clear_pass_identifier;
    }

    private static PreparedFrame prepareClearFrame() throws Exception {
        PreparedFrame frame = new PreparedFrame();
        ResourceHandle[] handles = new ResourceHandle[2];
        LogicalResourceRegistry registry = new LogicalResourceRegistry(1301L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            handles[0] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE,
                            ResourceUsage.PRESENT)), List.of(), List.of());
            handles[1] = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)), List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ClearGraphConfiguration configuration = new ClearGraphConfiguration(m_width, m_height,
                new double[] {0.25, 0.5, 0.75, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "clear.readback", m_readback_byte_count);
        GraphDefinition definition = RenderingGraphFactory.createClearGraph(1301L, 1L,
                configuration, handles[0],
                ResourceRange.createImageRange(1, 0, 1, 0, 1), handles[1],
                ResourceRange.createImageRange(2, 0, 1, 0, 1), new GraphIdentityAllocator());
        frame.m_clear_pass_identifier = definition.getPassNodes().get(0).getPassIdentifier();
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                BarriEww.Core.Rendering.Foundation.RenderingLimits.createDevelopmentDefaults(),
                1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        RenderGraphCompiler compiler = new RenderGraphCompiler();
        RenderingDescriptionEditor editor =
                preparation.openPassEditor(frame.m_clear_pass_identifier);
        ClearPassHelper.declareClearPass(editor, configuration, handles[0],
                ResourceRange.createImageRange(1, 0, 1, 0, 1), handles[1],
                ResourceRange.createImageRange(2, 0, 1, 0, 1));
        editor.finish(true, emptySelection, List.of(), 1L);
        frame.m_plan = compiler.compile(preparation.freeze(snapshot), createCapabilities(),
                BarriEww.Core.Rendering.Foundation.RenderingLimits.createDevelopmentDefaults());
        frame.m_requests = new ResourceRequestBatch(m_execution_identity,
                List.of(new ResourceRequestEntry(handles[0], 1L, 1L,
                                new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                                        ImageDimension.TWO_DIMENSIONAL,
                                        CommandStreamImageFormat.R8G8B8A8_UNORM, m_width,
                                        m_height, 1, 1, 1, 1,
                                        Set.of(ResourceUsage.COLOR_ATTACHMENT,
                                                ResourceUsage.TRANSFER_SOURCE,
                                                ResourceUsage.PRESENT)),
                                List.of(ResourceRange.createImageRange(1, 0, 1, 0, 1)), List.of(),
                                0L),
                        new ResourceRequestEntry(handles[1], 1L, 1L,
                                new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                                        ImageDimension.TWO_DIMENSIONAL,
                                        CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1,
                                        1, 1, 1,
                                        Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)),
                                List.of(ResourceRange.createImageRange(2, 0, 1, 0, 1)), List.of(),
                                0L)),
                List.of(), List.of());
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(frame.m_plan,
                new FrameResourceView(m_execution_identity, 1L),
                BarriEww.Core.Rendering.Foundation.RenderingLimits.createDevelopmentDefaults());
        taskBuilder.beginSubmissionBatch(frame.m_clear_pass_identifier, 0, List.of());
        frame.m_tasks = taskBuilder.finish();
        frame.m_color_handle = handles[0];
        return frame;
    }

    /** Fake transport that records the requests and replays a scripted progress sequence. */
    private static final class FakeTransport implements RenderingFrameTransport {
        private final Deque<FrameProgress> m_progress = new ArrayDeque<>();
        private final List<byte[]> m_requests = new ArrayList<>();
        private final List<Long> m_released_ticket_tokens = new ArrayList<>();
        private final List<Long> m_released_table_tokens = new ArrayList<>();
        private boolean m_realize_fails;
        private long m_frame_table_token = 501L;
        private long m_ticket_token = 601L;

        @Override
        public long realizeFrame(long runtimeToken, byte[] request)
                throws RenderingOperationException {
            m_requests.add(request);
            if (m_realize_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "realize", "fake realize failure", null));
            }
            return m_frame_table_token;
        }

        @Override
        public long enqueueFrame(long runtimeToken, byte[] request)
                throws RenderingOperationException {
            m_requests.add(request);
            return m_ticket_token;
        }

        @Override
        public void submitReady(long runtimeToken, long ticketToken) {
        }

        @Override
        public FrameProgress pollExecution(long runtimeToken, long ticketToken,
                                           long afterReceiptSequence) {
            return m_progress.isEmpty()
                ? new FrameProgress(FrameProgress.m_native_state_submitted, 1L, new byte[0])
                : m_progress.removeFirst();
        }

        @Override
        public void releaseExecution(long runtimeToken, long ticketToken) {
            m_released_ticket_tokens.add(ticketToken);
        }

        @Override
        public void releaseFrameResources(long runtimeToken, long frameTableToken) {
            m_released_table_tokens.add(frameTableToken);
        }
    }

    @Test
    void aFailedExecutionStillReleasesItsRegistryEntries() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        transport.m_progress.add(
            new FrameProgress(FrameProgress.m_native_state_failed, 1L, new byte[0]));
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 16L);

        assertThrows(RenderingOperationException.class,
            () -> executor.execute(frame.m_plan, frame.m_requests, frame.m_tasks, null));

        assertEquals(List.of(601L), transport.m_released_ticket_tokens);
        assertEquals(List.of(501L), transport.m_released_table_tokens);
    }

    @Test
    void executeEncodesBothRequestsAndReturnsTheReadbackBytes() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        byte[] expectedReadback = new byte[(int) m_readback_byte_count];
        java.util.Arrays.fill(expectedReadback, (byte) 0x5A);
        transport.m_progress.add(new FrameProgress(FrameProgress.m_native_state_completed, 3L,
                expectedReadback));
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 16L);

        FrameExecutionOutcome outcome = executor.execute(frame.m_plan, frame.m_requests,
                frame.m_tasks, new ReadbackDeclaration("clear.readback", 0L,
                        (int) m_readback_byte_count));

        assertEquals(501L, outcome.getFrameTableToken());
        assertEquals(601L, outcome.getTicketToken());
        assertEquals(3L, outcome.getLastReceiptSequence());
        assertArrayEquals(expectedReadback, outcome.getReadbackBytes());
        assertEquals(2, transport.m_requests.size());
        /* The frame's registry entries are dropped as soon as the frame is terminal: a surface that
           never releases them exhausts the runtime registry after a few hundred frames. */
        assertEquals(List.of(601L), transport.m_released_ticket_tokens);
        assertEquals(List.of(501L), transport.m_released_table_tokens);
        /* The enqueue request must carry the realized frame table token in its header. */
        MemorySegment enqueueRequest = MemorySegment.ofArray(transport.m_requests.get(1));
        assertEquals(501L, enqueueRequest.get(java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED
                .withOrder(java.nio.ByteOrder.LITTLE_ENDIAN), 80L));
    }

    @Test
    void executeReportsTerminalFailureStates() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        transport.m_progress.add(new FrameProgress(
                FrameProgress.m_native_state_device_lost, 2L, new byte[0]));
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 4L);

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> executor.execute(frame.m_plan, frame.m_requests, frame.m_tasks, null));
        assertTrue(failure.getMessage().contains("native state 8"));
    }

    @Test
    void executeReportsAnExhaustedPollBudget() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 3L);

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> executor.execute(frame.m_plan, frame.m_requests, frame.m_tasks, null));
        assertTrue(failure.getMessage().contains("did not complete within the poll budget"));
    }

    @Test
    void executePropagatesRealizationFailures() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        transport.m_realize_fails = true;
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 4L);

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> executor.execute(frame.m_plan, frame.m_requests, frame.m_tasks, null));
        assertTrue(failure.getMessage().contains("fake realize failure"));
        assertEquals(1, transport.m_requests.size());
    }

    @Test
    void executorRejectsMismatchedInputs() throws Exception {
        PreparedFrame frame = prepareClearFrame();
        FakeTransport transport = new FakeTransport();
        RenderingFrameExecutor executor = new RenderingFrameExecutor(transport, 9L, 4L);
        ExecutionIdentity otherIdentity = new ExecutionIdentity(1301L, 1L, 2L, 0L);
        FramePlan otherPlan = new FramePlan(otherIdentity, List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of());

        RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                () -> executor.execute(otherPlan, frame.m_requests, frame.m_tasks, null));
        assertTrue(failure.getMessage().contains("different executions"));
    }
}
