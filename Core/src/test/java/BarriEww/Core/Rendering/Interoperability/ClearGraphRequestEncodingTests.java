package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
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
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Proves that the encoder's realize request survives the real Native decoder, its plan consistency
 * pass and the runtime boundary. The runtime has no device backend attached in this process, so the
 * expected outcome is the documented "no resource driver" failure after full validation.
 */
@Tag("nativeIntegration")
class ClearGraphRequestEncodingTests {

    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(701L, 1L, 1L, 0L);
    private static final int m_width = 16;
    private static final int m_height = 16;
    private static final long m_readback_byte_count = (long) m_width * m_height * 4L;

    private static NativeRenderingProtocolBinding openBinding() throws Exception {
        String nativeLibraryPath = System.getProperty("barrieww.nativeLibraryPath");
        if (nativeLibraryPath == null || nativeLibraryPath.isBlank()) {
            throw new IllegalStateException(
                    "barrieww.nativeLibraryPath is required for native integration tests");
        }
        return NativeRenderingProtocolBinding.open(Path.of(nativeLibraryPath));
    }

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ClearGraphConfiguration createConfiguration() {
        return new ClearGraphConfiguration(m_width, m_height,
                new double[] {0.25, 0.5, 0.75, 1.0}, 1.0f, 0,
                CommandStreamImageFormat.R8G8B8A8_UNORM, CommandStreamImageFormat.D32_FLOAT,
                "clear.readback", m_readback_byte_count);
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRange depthRange() {
        return ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1);
    }

    @Test
    void encodedRealizeRequestPassesNativeDecodingAndPlanConsistency() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(701L, 4);
        ResourceHandle colorHandle;
        ResourceHandle depthHandle;
        ResourceHandle readbackHandle;
        try (ResourceEditTransaction editTransaction = registry.beginEdit(1L)) {
            colorHandle = editTransaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE,
                            ResourceUsage.PRESENT)), List.of(), List.of());
            depthHandle = editTransaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1, 1, 1, 1,
                    Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)), List.of(), List.of());
            readbackHandle = editTransaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, m_readback_byte_count, 4L,
                    CommandStreamBufferMemoryKind.HOST_VISIBLE_READBACK,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION, ResourceUsage.HOST_READ)),
                    List.of(), List.of());
            editTransaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ClearGraphConfiguration configuration = createConfiguration();
        GraphDefinition definition = RenderingGraphFactory.createClearGraph(701L, 1L,
                configuration, colorHandle, colorRange(), depthHandle, depthRange(),
                readbackHandle, ResourceRange.createBufferRange(0L, m_readback_byte_count),
                new GraphIdentityAllocator());

        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, definition, List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        RenderingDescriptionEditor clearEditor =
                preparation.openPassEditor(definition.getPassNodes().get(0).getPassIdentifier());
        ClearPassHelper.declareClearPass(clearEditor, configuration, colorHandle, colorRange(),
                depthHandle, depthRange());
        clearEditor.finish(true, emptySelection, List.of(), 1L);
        preparation.openPassEditor(definition.getPassNodes().get(1).getPassIdentifier())
                .finish(true, emptySelection, List.of(), 1L);
        FramePlan framePlan = new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());

        ResourceRequestBatch requestBatch = new ResourceRequestBatch(m_execution_identity,
                List.of(new ResourceRequestEntry(colorHandle, 1L, 1L,
                                new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                                        ImageDimension.TWO_DIMENSIONAL,
                                        CommandStreamImageFormat.R8G8B8A8_UNORM, m_width,
                                        m_height, 1, 1, 1, 1,
                                        Set.of(ResourceUsage.COLOR_ATTACHMENT,
                                                ResourceUsage.TRANSFER_SOURCE,
                                                ResourceUsage.PRESENT)),
                                List.of(colorRange()), List.of(), 0L),
                        new ResourceRequestEntry(depthHandle, 1L, 1L,
                                new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                                        ImageDimension.TWO_DIMENSIONAL,
                                        CommandStreamImageFormat.D32_FLOAT, m_width, m_height, 1,
                                        1, 1, 1,
                                        Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT)),
                                List.of(depthRange()), List.of(), 0L),
                        new ResourceRequestEntry(readbackHandle, 1L, 1L,
                                new BufferResourceDescription(ResourceOwnership.TRANSIENT,
                                        m_readback_byte_count, 4L,
                                        CommandStreamBufferMemoryKind.HOST_VISIBLE_READBACK,
                                        Set.of(ResourceUsage.TRANSFER_DESTINATION,
                                                ResourceUsage.HOST_READ)),
                                List.of(ResourceRange.createBufferRange(0L, m_readback_byte_count)),
                                List.of(), 0L)),
                List.of(), List.of());

        byte[] createRequestBytes = RenderingProtocolGoldenGenerator.buildRuntimeCreateRequest();
        NativeRenderingProtocolBinding binding = openBinding();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment createRequest = arena.allocate(createRequestBytes.length, 8L);
            MemorySegment.copy(createRequestBytes, 0, createRequest, ValueLayout.JAVA_BYTE, 0L,
                    createRequestBytes.length);
            MemorySegment response = arena.allocate(65536L, 8L);
            assertEquals(0, binding.createRenderingRuntime(createRequest, response));
            long runtimeToken = response.get(m_long_layout, 32L);

            MemorySegment target = arena.allocate(65536L, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            RenderingFrameRequestEncoder.writeRealize(writer, 1L, m_execution_identity, framePlan,
                    requestBatch);
            MemorySegment request = writer.finish();

            int realizeStatus = binding.realizeRenderingFrame(runtimeToken, request, response);

            assertEquals(RenderingResponseView.m_operation_status_operation_failed, realizeStatus,
                    "native decoder or plan consistency rejected the encoded realize request");
            RenderingResponseView responseView = RenderingResponseReader.decode(response);
            String detailText = RenderingResponseReader.readDetailText(responseView);
            assertTrue(detailText.contains("no resource driver is attached to this runtime"),
                    "unexpected native detail: " + detailText);

            assertEquals(0, binding.destroyRenderingRuntime(runtimeToken, response));
        } finally {
            binding.close();
        }
    }
}
