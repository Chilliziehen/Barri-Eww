package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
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
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests of the realize/enqueue encoder: envelope shape, windows and explicit refusals. */
class RenderingFrameRequestEncoderTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(702L, 1L, 1L, 0L);
    private static final int m_width = 8;
    private static final int m_height = 8;
    private static final long m_readback_byte_count = (long) m_width * m_height * 4L;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ClearGraphConfiguration createConfiguration() {
        return new ClearGraphConfiguration(m_width, m_height,
                new double[] {0.1, 0.2, 0.3, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "clear.readback", m_readback_byte_count);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRange depthRange() {
        return ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRequestEntry colorEntry(ResourceHandle handle) {
        return new ResourceRequestEntry(handle, 1L, 1L, new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE,
                        ResourceUsage.PRESENT)), List.of(colorRange()), List.of(), 0L);
    }

    private static ResourceRequestEntry depthEntry(ResourceHandle handle) {
        return new ResourceRequestEntry(handle, 1L, 1L, new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)), List.of(depthRange()),
                List.of(), 0L);
    }

    private static ResourceRequestEntry readbackEntry(ResourceHandle handle) {
        return new ResourceRequestEntry(handle, 1L, 1L, new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, m_readback_byte_count, 4L,
                CommandStreamBufferMemoryKind.HOST_VISIBLE_READBACK,
                Set.of(ResourceUsage.TRANSFER_DESTINATION, ResourceUsage.HOST_READ)),
                List.of(ResourceRange.createBufferRange(0L, m_readback_byte_count)), List.of(),
                0L);
    }

    /** Encoded clear graph plus the handles its requests refer to. */
    private static final class EncodedClearGraph {
        private FramePlan m_frame_plan;
        private ResourceRequestBatch m_requests;
        private ResourceHandle m_color_handle;
        private ResourceHandle m_depth_handle;
        private ResourceHandle m_readback_handle;
    }

    private static EncodedClearGraph encodeClearGraphPlan() throws Exception {
        EncodedClearGraph encoded = new EncodedClearGraph();
        ResourceHandle[] handles = new ResourceHandle[3];
        LogicalResourceRegistry registry = new LogicalResourceRegistry(702L, 4);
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
            handles[2] = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, m_readback_byte_count, 4L,
                    CommandStreamBufferMemoryKind.HOST_VISIBLE_READBACK,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION, ResourceUsage.HOST_READ)),
                    List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ClearGraphConfiguration configuration = createConfiguration();
        GraphDefinition definition = RenderingGraphFactory.createClearGraph(702L, 1L,
                configuration, handles[0], colorRange(), handles[1], depthRange(),
                new GraphIdentityAllocator());
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        RenderingDescriptionEditor clearEditor =
                preparation.openPassEditor(definition.getPassNodes().get(0).getPassIdentifier());
        ClearPassHelper.declareClearPass(clearEditor, configuration, handles[0], colorRange(),
                handles[1], depthRange());
        clearEditor.finish(true, emptySelection, List.of(), 1L);
        encoded.m_frame_plan = new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
        encoded.m_requests = new ResourceRequestBatch(m_execution_identity,
                List.of(colorEntry(handles[0]), depthEntry(handles[1])), List.of(), List.of());
        encoded.m_color_handle = handles[0];
        encoded.m_depth_handle = handles[1];
        return encoded;
    }

    private static Map<Integer, long[]> readDirectory(MemorySegment envelope) {
        assertEquals(RenderingRequestWriter.m_request_magic,
                envelope.get(m_integer_layout, 0L));
        int sectionCount = envelope.get(m_integer_layout, 72L);
        Map<Integer, long[]> directory = new LinkedHashMap<>();
        for (int entryIndex = 0; entryIndex < sectionCount; entryIndex++) {
            long entryOffset = RenderingRequestWriter.m_header_byte_size
                    + (long) entryIndex * RenderingRequestWriter.m_section_entry_byte_size;
            int sectionType = envelope.get(m_integer_layout, entryOffset);
            int stride = envelope.get(m_integer_layout, entryOffset + 4L);
            long byteOffset = envelope.get(m_long_layout, entryOffset + 8L);
            long elementCount = envelope.get(m_long_layout, entryOffset + 16L);
            long byteSize = envelope.get(m_long_layout, entryOffset + 24L);
            directory.put(sectionType, new long[] {stride, byteOffset, elementCount, byteSize});
        }
        return directory;
    }

    @Test
    void realizeEnvelopeCarriesThePlanResourceAndOutputSections() throws Exception {
        EncodedClearGraph encoded = encodeClearGraphPlan();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(65536L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            RenderingFrameRequestEncoder.writeRealize(writer, 3L, m_execution_identity,
                    encoded.m_frame_plan, encoded.m_requests);
            MemorySegment envelope = writer.finish();

            assertEquals(RenderingFrameRequestEncoder.m_operation_realize,
                    envelope.get(m_integer_layout, 12L));
            assertEquals(3L, envelope.get(m_long_layout, 24L));
            Map<Integer, long[]> directory = readDirectory(envelope);
            assertEquals(1L, directory.get(RenderingProtocolSection.m_planned_passes)[2]);
            assertEquals(1L, directory.get(RenderingProtocolSection.m_rendering_scopes)[2]);
            assertEquals(2L, directory.get(RenderingProtocolSection.m_pass_attachments)[2]);
            assertEquals(2L, directory.get(RenderingProtocolSection.m_resource_requests)[2]);
            assertEquals(2L, directory.get(RenderingProtocolSection.m_image_descriptions)[2]);
            assertEquals(2L, directory.get(RenderingProtocolSection.m_graph_outputs)[2]);
            assertTrue(directory.get(RenderingProtocolSection.m_data_bytes)[3] > 0L);
        }
    }

    @Test
    void enqueueEnvelopeCarriesTasksSlotsAndTheNamedReadback() throws Exception {
        EncodedClearGraph encoded = encodeClearGraphPlan();
        long clearPassIdentifier = encoded.m_frame_plan.getPasses().get(0).getPassIdentifier();
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(encoded.m_frame_plan,
                new FrameResourceView(m_execution_identity, 5L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = taskBuilder.beginSubmissionBatch(clearPassIdentifier, 0, List.of());
        try (Arena commandArena = Arena.ofConfined()) {
            MemorySegment commandStream = commandArena.allocate(8L, 8L);
            commandStream.set(ValueLayout.JAVA_BYTE, 0L, (byte) 0x22);
            int clearUseIndex = findUseIndex(encoded.m_frame_plan, clearPassIdentifier,
                    encoded.m_color_handle);
            taskBuilder.appendTask(batchIdentifier, RenderTaskKind.GRAPHICS, 0L,
                    encoded.m_frame_plan.getPasses().get(0).getPreparedPass()
                            .getRenderingScopes().get(0).getScopeIdentifier(),
                    commandStream.asReadOnly(),
                    allUseIndices(encoded.m_frame_plan, clearPassIdentifier), List.of());
            RenderTaskBatch taskBatch = taskBuilder.finish();

            try (Arena arena = Arena.ofConfined()) {
                MemorySegment target = arena.allocate(65536L, 8L);
                RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
                List<ResourceRequestEntry> entries = List.of(
                        colorEntry(encoded.m_color_handle), depthEntry(encoded.m_depth_handle));
                RenderingFrameRequestEncoder.writeEnqueue(writer, 4L, m_execution_identity, 77L,
                        encoded.m_frame_plan, taskBatch, entries,
                        new ReadbackDeclaration("clear.readback", 0L, (int) m_readback_byte_count));
                MemorySegment envelope = writer.finish();

                assertEquals(RenderingFrameRequestEncoder.m_operation_enqueue,
                        envelope.get(m_integer_layout, 12L));
                assertEquals(77L, envelope.get(m_long_layout, 80L));
                Map<Integer, long[]> directory = readDirectory(envelope);
                assertEquals(1L, directory.get(RenderingProtocolSection.m_render_tasks)[2]);
                assertEquals(1L, directory.get(RenderingProtocolSection.m_submission_batches)[2]);
                assertEquals(2L, directory.get(RenderingProtocolSection.m_use_indices)[2]);
                assertEquals(1L, directory.get(RenderingProtocolSection.m_command_streams)[2]);
                assertEquals(8L, directory.get(RenderingProtocolSection.m_command_bytes)[3]);
                assertEquals(2L, directory.get(RenderingProtocolSection.m_resource_slots)[2]);
                assertEquals(1L, directory.get(RenderingProtocolSection.m_readback_request)[2]);

                long dataOffset = directory.get(RenderingProtocolSection.m_data_bytes)[1];
                long dataSize = directory.get(RenderingProtocolSection.m_data_bytes)[3];
                byte[] nameBytes = new byte[(int) dataSize];
                for (int byteIndex = 0; byteIndex < nameBytes.length; byteIndex++) {
                    nameBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE,
                            dataOffset + byteIndex);
                }
                assertArrayEquals("clear.readback".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        nameBytes);
            }
        }
    }

    @Test
    void readbackDeclarationValidatesItsDomainAndComparesByValue() {
        ReadbackDeclaration declaration = new ReadbackDeclaration("clear.readback", 4L, 16);
        assertEquals("clear.readback", declaration.getOutputName());
        assertEquals(4L, declaration.getByteOffset());
        assertEquals(16, declaration.getByteCount());
        assertArrayEquals("clear.readback".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                declaration.getOutputNameBytes());
        assertEquals(new ReadbackDeclaration("clear.readback", 4L, 16), declaration);
        assertEquals(new ReadbackDeclaration("clear.readback", 4L, 16).hashCode(),
                declaration.hashCode());
        assertNotEquals(new ReadbackDeclaration("clear.readback", 0L, 16), declaration);
        assertThrows(IllegalArgumentException.class,
                () -> new ReadbackDeclaration(" ", 0L, 16));
        assertThrows(IllegalArgumentException.class,
                () -> new ReadbackDeclaration("out", -1L, 16));
        assertThrows(IllegalArgumentException.class,
                () -> new ReadbackDeclaration("out", 0L, 0));
    }

    @Test
    void realizePacksUploadPayloadIntoDataBytes() throws Exception {
        EncodedClearGraph encoded = encodeClearGraphPlan();
        ResourceHandle uploadTarget = new ResourceHandle(99L, 1, 1L,
                BarriEww.Core.Rendering.Foundation.ResourceKind.BUFFER);
        ResourceRequestEntry uploadEntry = new ResourceRequestEntry(uploadTarget, 1L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 16L, 4L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(ResourceRange.createBufferRange(0L, 16L)), List.of(), 0L);
        byte[] payload = new byte[] {9, 8, 7, 6, 5, 4, 3, 2, 1, 0, 1, 2, 3, 4, 5, 6};
        BarriEww.Core.Rendering.Resources.ResourceUpload upload =
                new BarriEww.Core.Rendering.Resources.ResourceUpload(7L, uploadTarget,
                        ResourceRange.createBufferRange(0L, 16L),
                        BarriEww.Core.Rendering.Resources.ResourceUploadKind.HOST_WRITE, payload,
                        0L, 0L, 1L);
        ResourceRequestBatch batchWithUpload = new ResourceRequestBatch(m_execution_identity,
                List.of(colorEntry(encoded.m_color_handle), depthEntry(encoded.m_depth_handle),
                        uploadEntry), List.of(upload), List.of());

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(65536L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            RenderingFrameRequestEncoder.writeRealize(writer, 6L, m_execution_identity,
                    encoded.m_frame_plan, batchWithUpload);
            MemorySegment envelope = writer.finish();
            Map<Integer, long[]> directory = readDirectory(envelope);
            assertEquals(1L, directory.get(RenderingProtocolSection.m_resource_uploads)[2]);
            long dataOffset = directory.get(RenderingProtocolSection.m_data_bytes)[1];
            for (int byteIndex = 0; byteIndex < payload.length; byteIndex++) {
                assertEquals(payload[byteIndex],
                        envelope.get(ValueLayout.JAVA_BYTE, dataOffset + byteIndex));
            }
        }
    }

    @Test
    void encoderRefusesWorkItCannotExpress() throws Exception {
        EncodedClearGraph encoded = encodeClearGraphPlan();
        long clearPassIdentifier = encoded.m_frame_plan.getPasses().get(0).getPassIdentifier();
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(encoded.m_frame_plan,
                new FrameResourceView(m_execution_identity, 6L),
                RenderingLimits.createDevelopmentDefaults());
        long batchIdentifier = taskBuilder.beginSubmissionBatch(clearPassIdentifier, 0, List.of());
        try (Arena commandArena = Arena.ofConfined()) {
            MemorySegment commandStream = commandArena.allocate(8L, 8L);
            taskBuilder.appendTask(batchIdentifier, RenderTaskKind.GRAPHICS, 0L,
                    encoded.m_frame_plan.getPasses().get(0).getPreparedPass()
                            .getRenderingScopes().get(0).getScopeIdentifier(),
                    commandStream.asReadOnly(),
                    allUseIndices(encoded.m_frame_plan, clearPassIdentifier), List.of());
            RenderTaskBatch taskBatch = taskBuilder.finish();
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment target = arena.allocate(65536L, 8L);
                RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
                assertThrows(RenderingOperationException.class,
                        () -> RenderingFrameRequestEncoder.writeEnqueue(writer, 5L,
                                m_execution_identity, 0L, encoded.m_frame_plan, taskBatch,
                                List.of(), null));
            }
        }
        /* A batch whose pass owns a rendering scope may carry no task: the scope is the work. */
        RenderTaskBuilder zeroTaskBuilder = new RenderTaskBuilder(encoded.m_frame_plan,
                new FrameResourceView(m_execution_identity, 7L),
                RenderingLimits.createDevelopmentDefaults());
        zeroTaskBuilder.beginSubmissionBatch(clearPassIdentifier, 0, List.of());
        RenderTaskBatch scopeOnlyBatch = zeroTaskBuilder.finish();
        assertTrue(scopeOnlyBatch.getTasks().isEmpty());
        assertTrue(scopeOnlyBatch.getSubmissionBatches().get(0).isScopeOnly());
    }

    private static List<Integer> allUseIndices(FramePlan framePlan, long passIdentifier) {
        List<Integer> useIndices = new java.util.ArrayList<>();
        List<BarriEww.Core.Rendering.Graph.PlannedResourceUse> uses = framePlan.getResourceUses();
        for (int useIndex = 0; useIndex < uses.size(); useIndex++) {
            if (uses.get(useIndex).getPassIdentifier() == passIdentifier) {
                useIndices.add(useIndex);
            }
        }
        return useIndices;
    }

    private static int findUseIndex(FramePlan framePlan, long passIdentifier,
                                    ResourceHandle handle) {
        List<BarriEww.Core.Rendering.Graph.PlannedResourceUse> uses = framePlan.getResourceUses();
        for (int useIndex = 0; useIndex < uses.size(); useIndex++) {
            if (uses.get(useIndex).getPassIdentifier() == passIdentifier
                    && uses.get(useIndex).getResourceHandle().equals(handle)) {
                return useIndex;
            }
        }
        throw new IllegalStateException("no use of that handle in the pass");
    }
}
