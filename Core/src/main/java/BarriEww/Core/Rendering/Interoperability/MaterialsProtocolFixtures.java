package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless builder; the generator runs once on the coordination thread.
 * Emits the two protocol fixtures a device probe needs to prove that material sections are not only
 * decoded but materialized and consumed: a realize request carrying the minimal composite material
 * (two shader blobs, one binding layout, one pipeline, one sampled texture) and an enqueue request
 * naming the matching pipeline and binding slots plus the full-screen draw that samples the source
 * image, so a recorder can be asked how many pipelines it materialized and the presentation image
 * can be read back to see the drawn pixels.
 */
public final class MaterialsProtocolFixtures {
    /** Graph identity of the fixture frame. */
    public static final long m_graph_identifier = 8801L;
    /** Frame extent of the fixture frame, in texels. */
    public static final int m_extent = 16;
    /** Readback width/height the fixture's presentation output advertises. */
    public static final long m_parameter_registration_token = 9401L;

    private MaterialsProtocolFixtures() {
    }

    private static DeviceCapabilities createCapabilities() {
        /* The source is RGBA8 and the presentation image BGRA8: the host frame's own format and
           the surface's, so the sampled draw has a channel order to reorder. */
        return new DeviceCapabilities(7L, 0, 0b111L, 16384, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(1,
                        new FormatCapabilities(1, 0b100000011L, 0b10, true, false),
                        2, new FormatCapabilities(2, 0b100000011L, 0b10, true, false)));
    }

    private static HostCompositeFrame prepareFrame() throws RenderingOperationException {
        return HostCompositeFrame.prepare(m_graph_identifier, 1L,
                new ExecutionIdentity(m_graph_identifier, 1L, 1L, 0L),
                CommandStreamImageFormat.B8G8R8A8_UNORM, m_extent, m_extent, "swapchain.color",
                9001L, 9002L, m_parameter_registration_token,
                HostCompositeFrame.CompositeMode.SAMPLE, CommandStreamImageFormat.R8G8B8A8_UNORM,
                createCapabilities(), RenderingLimits.createDevelopmentDefaults(), 1L);
    }

    /**
     * @return byte[] Realize request that carries the composite material sections
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildRealizeRequest() throws RenderingOperationException {
        HostCompositeFrame frame = prepareFrame();
        /* The material's texture must name an image the request batch carries: the frame's own
           source image, which only the frame's bound material knows. */
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(1 << 20, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 32);
            RenderingFrameRequestEncoder.writeRealize(writer, 1L,
                    frame.getFramePlan().getExecutionIdentity(), frame.getFramePlan(),
                    frame.getRequestBatch(), frame.getMaterialFixtures());
            return copyOut(writer.finish());
        }
    }

    /**
     * @return byte[] Enqueue request naming the same pipeline and binding slots
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildEnqueueRequest() throws RenderingOperationException {
        HostCompositeFrame frame = prepareFrame();
        MaterialsEncodingFixtures materialFixtures = Objects.requireNonNull(
                frame.getMaterialFixtures(), "the fixture frame must carry a material");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(1 << 20, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 32);
            RenderingFrameRequestEncoder.writeEnqueue(writer, 2L,
                    frame.getFramePlan().getExecutionIdentity(), 1L, frame.getFramePlan(),
                    frame.getTaskBatch(), frame.getRequestBatch().getEntries(), null,
                    materialFixtures.bindingSlots(), materialFixtures.pipelineSlots());
            return copyOut(writer.finish());
        }
    }

    /**
     * @param String[] arguments Output directory as its single element
     * @throws Exception When the directory cannot be created or a fixture cannot be written
     */
    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 1) {
            System.err.println("usage: MaterialsProtocolFixtures <outputDirectory>");
            System.exit(2);
            return;
        }
        Path outputDirectory = Path.of(arguments[0]);
        Files.createDirectories(outputDirectory);
        Path realizeFixture = outputDirectory.resolve(
                "MaterialsRealizationRequestVersionOne.bin");
        Files.write(realizeFixture, buildRealizeRequest());
        System.out.println("wrote " + realizeFixture);
        Path enqueueFixture = outputDirectory.resolve("MaterialsEnqueueRequestVersionOne.bin");
        Files.write(enqueueFixture, buildEnqueueRequest());
        System.out.println("wrote " + enqueueFixture);
    }

    private static byte[] copyOut(MemorySegment envelope) {
        byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
        for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
            envelopeBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
        }
        return envelopeBytes;
    }

    /**
     * @return List<SlotSelection> Pipeline slots the fixture enqueue names
     */
    public static List<SlotSelection> pipelineSlots() {
        return MaterialsEncodingFixtures.builtin().pipelineSlots();
    }
}
