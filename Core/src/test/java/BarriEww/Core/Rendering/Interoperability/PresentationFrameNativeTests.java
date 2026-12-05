package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Proves a presentation-only frame (a PRESENTATION output and no readback declaration) is accepted
 * by the real Native decoder, not just by the golden generator. The runtime has no device attached,
 * so the expected outcome is the boundary's own business failure rather than a decode rejection.
 */
@Tag("nativeIntegration")
class PresentationFrameNativeTests {
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(7301L, 1L, 1L, 0L);

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(7L, 0, 0b111L, 16384, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(2,
                        new FormatCapabilities(2, 0b11L, 0b1, true, false)));
    }

    @Test
    void presentationOnlyFrameIsDecodedAndRejectedOnlyByTheMissingDevice() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        HostColorFrame frame = HostColorFrame.preparePresentation(7301L, 1L, m_execution_identity,
                CommandStreamImageFormat.B8G8R8A8_UNORM, 16, 16,
                new double[] {0.05, 0.10, 0.20, 1.0}, "swapchain.color", 9001L,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(), 1L);

        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(
                new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0),
                RenderingLimits.createDevelopmentDefaults());
        NativeRenderingProtocolBinding binding =
                NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);
            assertTrue(runtimeToken > 0L);

            byte[] realizeBytes = encodeRealize(frame);
            MemorySegment realizeRequest = arena.allocate(realizeBytes.length, 8L);
            MemorySegment.copy(realizeBytes, 0, realizeRequest, ValueLayout.JAVA_BYTE, 0L,
                    realizeBytes.length);

            assertEquals(RenderingResponseView.m_operation_status_operation_failed,
                    binding.realizeRenderingFrame(runtimeToken, realizeRequest, response));
            RenderingResponseView responseView = RenderingResponseReader.decode(response);
            assertTrue(RenderingResponseReader.readDetailText(responseView)
                    .contains("no resource driver is attached"));

            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }

    @Test
    void releasingUnknownRegistryEntriesReportsTheBoundaryFailure() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(
                new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0),
                RenderingLimits.createDevelopmentDefaults());
        NativeRenderingProtocolBinding binding =
                NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            NativeRenderingFrameTransport transport =
                    new NativeRenderingFrameTransport(Path.of(nativeLibraryPath), runtimeToken);
            try {
                /* An unknown token is the boundary's own rejection, so the call really reached it. */
                assertTrue(org.junit.jupiter.api.Assertions.assertThrows(
                        BarriEww.Core.Rendering.Foundation.RenderingOperationException.class,
                        () -> transport.releaseExecution(runtimeToken, 999999L))
                        .getMessage().contains("releaseExecution"));
                assertTrue(org.junit.jupiter.api.Assertions.assertThrows(
                        BarriEww.Core.Rendering.Foundation.RenderingOperationException.class,
                        () -> transport.releaseFrameResources(runtimeToken, 999999L))
                        .getMessage().contains("releaseFrameResources"));
            } finally {
                transport.close();
                assertEquals(RenderingResponseView.m_operation_status_success,
                        binding.destroyRenderingRuntime(runtimeToken, response));
            }
        } finally {
            binding.close();
        }
    }

    @Test
    void enqueueWithSlotSelectionsIsDecodedBeforeTheFrameTableIsChecked() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        HostCompositeFrame frame = HostCompositeFrame.prepare(7601L, 1L,
                new ExecutionIdentity(7601L, 1L, 1L, 0L), CommandStreamImageFormat.B8G8R8A8_UNORM,
                16, 16, "swapchain.color", 9101L, 9102L, createCapabilities(),
                RenderingLimits.createDevelopmentDefaults(), 1L);
        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(
                new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0),
                RenderingLimits.createDevelopmentDefaults());
        NativeRenderingProtocolBinding binding =
                NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            byte[] enqueueBytes = encodeEnqueueWithSlots(frame);
            MemorySegment enqueueRequest = arena.allocate(enqueueBytes.length, 8L);
            MemorySegment.copy(enqueueBytes, 0, enqueueRequest, ValueLayout.JAVA_BYTE, 0L,
                    enqueueBytes.length);
            final int enqueueStatus =
                    binding.enqueueRenderingFrame(runtimeToken, enqueueRequest, response);
            assertTrue(enqueueStatus != RenderingResponseView.m_operation_status_success);
            RenderingResponseView responseView = RenderingResponseReader.decode(response);
            String detail = RenderingResponseReader.readDetailText(responseView);
            /* The whole enqueue decoded, slots included: the boundary got past every section check
               and only failed where a device-bound executor would be needed. */
            assertTrue(detail.contains("no execution backend factory is attached"), detail);

            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }

    private static byte[] encodeEnqueueWithSlots(HostCompositeFrame frame) throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(262144L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            RenderingFrameRequestEncoder.writeEnqueue(writer, 2L,
                    frame.getFramePlan().getExecutionIdentity(), 999999L, frame.getFramePlan(),
                    frame.getTaskBatch(), frame.getRequestBatch().getEntries(), null,
                    java.util.List.of(new SlotSelection(11L, 21L), new SlotSelection(12L, 22L)),
                    java.util.List.of(new SlotSelection(31L, 41L)));
            MemorySegment envelope = writer.finish();
            byte[] requestBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < requestBytes.length; byteIndex++) {
                requestBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return requestBytes;
        }
    }

    @Test
    void realizeWithMaterialSectionsIsDecodedBeforeTheDeviceIsNeeded() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        assertTrue(nativeLibraryPath != null && !nativeLibraryPath.isBlank(),
                "barrieww.nativeLibraryPath is required");
        HostCompositeFrame frame = HostCompositeFrame.prepare(7701L, 1L,
                new ExecutionIdentity(7701L, 1L, 1L, 0L), CommandStreamImageFormat.B8G8R8A8_UNORM,
                16, 16, "swapchain.color", 9201L, 9202L, createCapabilities(),
                RenderingLimits.createDevelopmentDefaults(), 1L);
        /* The material's texture must name an image the request batch carries: the frame's own
           source image, bound under the frame's colour format. */
        MaterialsEncodingFixtures fixtures = MaterialsEncodingFixtures.builtin(
                frame.getSourceHandle(),
                CommandStreamImageFormat.B8G8R8A8_UNORM.rawImageFormatValue());
        byte[] createRequestBytes = RenderingRuntimeRequestWriter.buildCreateRequest(
                new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0),
                RenderingLimits.createDevelopmentDefaults());
        NativeRenderingProtocolBinding binding =
                NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment request = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, request, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.createRenderingRuntime(request, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            byte[] realizeBytes = encodeRealizeWithMaterials(frame, fixtures,
                    createParameterBatch(frame));
            MemorySegment realizeRequest = arena.allocate(realizeBytes.length, 8L);
            MemorySegment.copy(realizeBytes, 0, realizeRequest, ValueLayout.JAVA_BYTE, 0L,
                    realizeBytes.length);
            final int realizeStatus =
                    binding.realizeRenderingFrame(runtimeToken, realizeRequest, response);
            RenderingResponseView responseView = RenderingResponseReader.decode(response);
            String detail = RenderingResponseReader.readDetailText(responseView);
            /* Every material section decoded: the boundary only failed where a device-bound
               resource driver would be needed. */
            assertTrue(realizeStatus != RenderingResponseView.m_operation_status_success);
            assertTrue(detail.contains("no resource driver is attached"), detail);

            assertEquals(RenderingResponseView.m_operation_status_success,
                    binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }

    /**
     * @param HostCompositeFrame frame Composite frame whose two images are already requested
     * @return ResourceRequestBatch The frame's images plus the material's parameter buffer
     */
    private static ResourceRequestBatch createParameterBatch(HostCompositeFrame frame) {
        final BarriEww.Core.Rendering.Resources.BufferResourceDescription bufferDescription =
                new BarriEww.Core.Rendering.Resources.BufferResourceDescription(
                        BarriEww.Core.Rendering.Resources.ResourceOwnership.BORROWED,
                        MaterialsEncodingFixtures.m_parameter_byte_size, 4L,
                        BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind.NONE,
                        java.util.Set.of(BarriEww.Core.Rendering.Resources.ResourceUsage.UNIFORM));
        final BarriEww.Core.Rendering.Foundation.ResourceRange bufferRange =
                bufferDescription.getWholeRange();
        final java.util.List<ResourceRequestEntry> entries =
                new java.util.ArrayList<>(frame.getRequestBatch().getEntries());
        final MaterialsEncodingFixtures builtinFixtures = MaterialsEncodingFixtures.builtin();
        entries.add(new ResourceRequestEntry(builtinFixtures.parameterBufferHandle(),
                frame.getFramePlan().getExecutionIdentity().getDefinitionRevision(),
                frame.getFramePlan().getExecutionIdentity().getDefinitionRevision(),
                bufferDescription, java.util.List.of(bufferRange), java.util.List.of(), 9301L));
        return new ResourceRequestBatch(frame.getFramePlan().getExecutionIdentity(), entries,
                java.util.List.of(), java.util.List.of());
    }

    private static byte[] encodeRealizeWithMaterials(HostCompositeFrame frame,
                                                     MaterialsEncodingFixtures fixtures,
                                                     ResourceRequestBatch requestBatch)
            throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(1 << 20, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 32);
            /* The fixtures instance is the hook itself: a method reference would fall back to the
               interface's empty module list and leave the blob offsets pointing at nothing. */
            RenderingFrameRequestEncoder.writeRealize(writer, 1L,
                    frame.getFramePlan().getExecutionIdentity(), frame.getFramePlan(),
                    requestBatch, fixtures);
            MemorySegment envelope = writer.finish();
            byte[] requestBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < requestBytes.length; byteIndex++) {
                requestBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return requestBytes;
        }
    }

    private static byte[] encodeRealize(HostColorFrame frame) throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(262144L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            RenderingFrameRequestEncoder.writeRealize(writer, 1L,
                    frame.getFramePlan().getExecutionIdentity(), frame.getFramePlan(),
                    frame.getRequestBatch());
            MemorySegment envelope = writer.finish();
            byte[] requestBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < requestBytes.length; byteIndex++) {
                requestBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return requestBytes;
        }
    }
}
