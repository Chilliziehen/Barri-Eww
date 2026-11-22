package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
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
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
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
    private static final int m_upload_byte_count = 16;
    private static final long m_upload_blob_offset = 8L;
    private static final byte m_upload_fill_byte = 0x5A;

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
        ImageResourceDescription imageDescription = new ImageResourceDescription(
                ResourceOwnership.ASSET, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, 320, 240, 1, 1, 1, 1,
                Set.of(ResourceUsage.SAMPLED, ResourceUsage.COLOR_ATTACHMENT));
        BufferResourceDescription bufferDescription = new BufferResourceDescription(
                ResourceOwnership.PERSISTENT, 4096L, 256L,
                CommandStreamBufferMemoryKind.HOST_VISIBLE_PERSISTENT_MAPPED,
                Set.of(ResourceUsage.TRANSFER_DESTINATION));
        ResourceHandle uploadBuffer = new ResourceHandle(6L, 1, 4L, ResourceKind.BUFFER);
        ResourceRequestEntry imageEntry = new ResourceRequestEntry(colorImage, 2L, 3L,
                imageDescription, List.of(colorRange), List.of(new CompletionToken(2L, 7, 11L)),
                0L);
        ResourceRequestEntry bufferEntry = new ResourceRequestEntry(uploadBuffer, 4L, 5L,
                bufferDescription, List.of(ResourceRange.createBufferRange(0L, 16L)), List.of(),
                0L);
        ResourceUpload upload = new ResourceUpload(1L, uploadBuffer,
                ResourceRange.createBufferRange(0L, 16L), ResourceUploadKind.HOST_WRITE,
                new byte[m_upload_byte_count], 0L, 0L, 7L);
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

            MemorySegment requests = writer.beginSection(
                    RenderingProtocolSection.m_resource_requests,
                    RenderingProtocolRecordLayout.m_resource_request_stride, 2L);
            RenderingProtocolRecords.writeResourceRequest(requests, 0L, imageEntry, 0L,
                    new RenderingProtocolRecords.IndexWindow(0, 1),
                    new RenderingProtocolRecords.IndexWindow(0, 1));
            RenderingProtocolRecords.writeResourceRequest(requests,
                    RenderingProtocolRecordLayout.m_resource_request_stride, bufferEntry, 0L,
                    new RenderingProtocolRecords.IndexWindow(1, 1),
                    new RenderingProtocolRecords.IndexWindow(1, 0));

            MemorySegment imageDescriptions = writer.beginSection(
                    RenderingProtocolSection.m_image_descriptions,
                    RenderingProtocolRecordLayout.m_image_description_stride, 1L);
            RenderingProtocolRecords.writeImageDescription(imageDescriptions, 0L,
                    imageDescription);

            MemorySegment bufferDescriptions = writer.beginSection(
                    RenderingProtocolSection.m_buffer_descriptions,
                    RenderingProtocolRecordLayout.m_buffer_description_stride, 1L);
            RenderingProtocolRecords.writeBufferDescription(bufferDescriptions, 0L,
                    bufferDescription);

            MemorySegment ranges = writer.beginSection(
                    RenderingProtocolSection.m_resource_ranges,
                    RenderingProtocolRecordLayout.m_resource_range_byte_size, 2L);
            RenderingProtocolRecords.writeResourceRange(ranges, 0L, colorRange);
            RenderingProtocolRecords.writeResourceRange(ranges,
                    RenderingProtocolRecordLayout.m_resource_range_byte_size,
                    ResourceRange.createBufferRange(0L, 16L));

            MemorySegment completionTokens = writer.beginSection(
                    RenderingProtocolSection.m_completion_tokens,
                    RenderingProtocolRecordLayout.m_completion_token_byte_size, 1L);
            RenderingProtocolRecords.writeCompletionToken(completionTokens, 0L,
                    new CompletionToken(2L, 7, 11L));

            MemorySegment uploads = writer.beginSection(
                    RenderingProtocolSection.m_resource_uploads,
                    RenderingProtocolRecordLayout.m_resource_upload_stride, 1L);
            RenderingProtocolRecords.writeResourceUpload(uploads, 0L, upload,
                    m_upload_blob_offset, m_upload_byte_count);

            MemorySegment dataBytes = writer.beginSection(
                    RenderingProtocolSection.m_data_bytes, 1,
                    m_upload_blob_offset + m_upload_byte_count);
            RenderingProtocolRecords.writeGraphOutputName(dataBytes, 0L, output);
            for (long byteOffset = m_upload_blob_offset;
                 byteOffset < m_upload_blob_offset + m_upload_byte_count; byteOffset++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset, m_upload_fill_byte);
            }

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
