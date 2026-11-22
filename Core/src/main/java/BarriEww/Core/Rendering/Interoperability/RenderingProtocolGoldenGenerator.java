package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.ResourceLifetime;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * @note ThreadSafety: Stateless; the generator owns one confined arena per call.
 * Writes the 0.2 rendering protocol fixtures into an explicit target directory. The generator only
 * touches the files it is asked to produce, so the Version 1 and BECS goldens stay untouched.
 */
public final class RenderingProtocolGoldenGenerator {
    /** Byte capacity reserved for the realization fixture; unused tail bytes are not written. */
    private static final long m_target_byte_capacity = 4096L;
    private static final int m_maximum_section_count = 16;

    private RenderingProtocolGoldenGenerator() {
    }

    /**
     * @param String[] arguments One argument: the directory that receives the fixtures
     * @throws IOException When the fixture cannot be written
     * @throws RenderingOperationException When the fixture cannot be encoded
     */
    public static void main(String[] arguments) throws IOException, RenderingOperationException {
        if (arguments.length != 1) {
            System.err.println(
                    "usage: RenderingProtocolGoldenGenerator <outputDirectory>");
            System.exit(2);
            return;
        }
        Path outputDirectory = Path.of(arguments[0]);
        Files.createDirectories(outputDirectory);
        Path realizationFixture =
                outputDirectory.resolve("FrameRealizationRequestVersionOne.bin");
        Files.write(realizationFixture, buildFrameRealizationRequest());
        System.out.println("wrote " + realizationFixture);
    }

    /**
     * @return byte[] Canonical realize request holding every implemented plan section
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static byte[] buildFrameRealizationRequest() throws RenderingOperationException {
        ResourceHandle colorImage =
                new ResourceHandle(5L, 3, 9L, ResourceKind.IMAGE);
        ResourceRange colorRange = ResourceRange.createImageRange(1, 0, 1, 0, 1);
        ResourceReference colorReference = ResourceReference.forLeaf(colorImage, colorRange);
        AttachmentConfiguration colorAttachment = new AttachmentConfiguration(0, colorReference,
                AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {0.1, 0.2, 0.3, 1.0}, WriteCoverage.FULL_RANGE, false);
        PlannedResourceUse plannedUse = new PlannedResourceUse(7L, colorImage, colorRange,
                BarriEww.Core.Rendering.Foundation.AccessMode.READ_WRITE,
                Set.of(ResourceUsage.SAMPLED, ResourceUsage.UNIFORM),
                Set.of(ResourceUsage.COLOR_ATTACHMENT), InitializationAction.CLEAR,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, List.of("fixture"));
        GraphOutputDeclaration output = new GraphOutputDeclaration("color", colorReference,
                GraphOutputKind.READBACK, ResourceUsage.HOST_READ);
        ResourceLifetime lifetime = new ResourceLifetime(colorImage, 0, 3,
                Set.of(ResourceUsage.COLOR_ATTACHMENT), false, false);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_target_byte_capacity, 8L);
            RenderingRequestWriter writer =
                    new RenderingRequestWriter(target, m_maximum_section_count);
            writer.writeHeader(2, 1L, new ExecutionIdentity(11L, 12L, 13L, 14L), 0L);

            MemorySegment passes = writer.beginSection(
                    RenderingProtocolSection.m_planned_passes,
                    RenderingProtocolRecordLayout.m_planned_pass_stride, 1L);
            RenderingProtocolRecords.writePlannedPass(passes, 0L, 7L, 1, 3,
                    PassExecutionDomain.COMPUTE, 0,
                    new RenderingProtocolRecords.IndexWindow(0, 1),
                    new RenderingProtocolRecords.IndexWindow(0, 1),
                    new RenderingProtocolRecords.IndexWindow(0, 0),
                    new RenderingProtocolRecords.IndexWindow(0, 0));

            MemorySegment uses = writer.beginSection(
                    RenderingProtocolSection.m_planned_resource_uses,
                    RenderingProtocolRecordLayout.m_planned_resource_use_stride, 1L);
            RenderingProtocolRecords.writePlannedResourceUse(uses, 0L, plannedUse);

            MemorySegment outputs = writer.beginSection(
                    RenderingProtocolSection.m_graph_outputs,
                    RenderingProtocolRecordLayout.m_graph_output_stride, 1L);
            RenderingProtocolRecords.writeGraphOutput(outputs, 0L, output, 0L, 5);

            MemorySegment lifetimes = writer.beginSection(
                    RenderingProtocolSection.m_resource_lifetimes,
                    RenderingProtocolRecordLayout.m_resource_lifetime_stride, 1L);
            RenderingProtocolRecords.writeResourceLifetime(lifetimes, 0L, lifetime);

            MemorySegment attachments = writer.beginSection(
                    RenderingProtocolSection.m_pass_attachments,
                    RenderingProtocolRecordLayout.m_pass_attachment_stride, 1L);
            RenderingProtocolRecords.writePassAttachment(attachments, 0L, 7L, 8L,
                    colorAttachment);

            MemorySegment scopes = writer.beginSection(
                    RenderingProtocolSection.m_rendering_scopes,
                    RenderingProtocolRecordLayout.m_rendering_scope_stride, 1L);
            RenderingProtocolRecords.writeRenderingScope(scopes, 0L, 7L, 8L,
                    new RenderArea(0, 0, 320, 240),
                    new RenderingProtocolRecords.IndexWindow(0, 1));

            MemorySegment dataBytes = writer.beginSection(
                    RenderingProtocolSection.m_data_bytes, 1, 5L);
            RenderingProtocolRecords.writeGraphOutputName(dataBytes, 0L, output);

            MemorySegment envelope = writer.finish();
            byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
                envelopeBytes[byteIndex] =
                        envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return envelopeBytes;
        }
    }
}
