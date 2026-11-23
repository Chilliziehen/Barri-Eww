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
import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import BarriEww.Core.Rendering.Bindings.BindingFrequency;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.BindingSlotDescription;
import BarriEww.Core.Rendering.Bindings.DescriptorKind;
import BarriEww.Core.Rendering.Bindings.PipelineAttachmentDescription;
import BarriEww.Core.Rendering.Bindings.PipelineBlendPreset;
import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Materials.MaterialClassification;
import BarriEww.Core.Rendering.Materials.MaterialRenderState;
import BarriEww.Core.Rendering.Materials.ShaderStageProgram;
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
    private static final int m_maximum_section_count = 24;
    private static final int m_upload_byte_count = 16;
    private static final long m_upload_blob_offset = 8L;
    private static final byte m_upload_fill_byte = 0x5A;
    private static final long m_vertex_shader_blob_offset = 24L;
    private static final long m_fragment_shader_blob_offset = 56L;
    private static final long m_shader_blob_byte_count = 32L;
    private static final byte m_vertex_shader_fill_byte = (byte) 0xC0;
    private static final byte m_fragment_shader_fill_byte = (byte) 0xD0;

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
        Path createFixture = outputDirectory.resolve("RuntimeCreateRequestVersionOne.bin");
        Files.write(createFixture, buildRuntimeCreateRequest());
        System.out.println("wrote " + createFixture);
        Path enqueueFixture = outputDirectory.resolve("FrameEnqueueRequestVersionOne.bin");
        Files.write(enqueueFixture, buildFrameEnqueueRequest());
        System.out.println("wrote " + enqueueFixture);
    }

    /**
     * @return byte[] Canonical enqueue request with tasks, batches, command streams and slots
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static byte[] buildFrameEnqueueRequest() throws RenderingOperationException {
        ResourceHandle resourceHandle = new ResourceHandle(5L, 3, 9L, ResourceKind.IMAGE);
        ResourceRange resourceRange = ResourceRange.createImageRange(1, 0, 1, 0, 1);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_target_byte_capacity, 8L);
            RenderingRequestWriter writer =
                    new RenderingRequestWriter(target, m_maximum_section_count);
            writer.writeHeader(3, 3L, new ExecutionIdentity(11L, 12L, 13L, 14L), 0L);

            MemorySegment tasks = writer.beginSection(
                    RenderingProtocolSection.m_render_tasks,
                    RenderingProtocolRecordLayout.m_render_task_stride, 1L);
            RenderingProtocolRecords.writeRenderTask(tasks, 0L, 1000L, 7L, 200L, 5L, 8L, 0,
                    RenderingProtocolCode.m_task_kind_graphics,
                    new RenderingProtocolRecords.IndexWindow(0, 2),
                    new RenderingProtocolRecords.IndexWindow(0, 0), 0,
                    new RenderingProtocolRecords.IndexWindow(0, 0));

            MemorySegment batches = writer.beginSection(
                    RenderingProtocolSection.m_submission_batches,
                    RenderingProtocolRecordLayout.m_submission_batch_stride, 1L);
            RenderingProtocolRecords.writeSubmissionBatch(batches, 0L, 200L, 7L, 0,
                    new RenderingProtocolRecords.IndexWindow(0, 1),
                    new RenderingProtocolRecords.IndexWindow(0, 0),
                    new RenderingProtocolRecords.IndexWindow(0, 2), 0);

            MemorySegment dependencies = writer.beginSection(
                    RenderingProtocolSection.m_execution_dependencies,
                    RenderingProtocolRecordLayout.m_execution_dependency_stride, 1L);
            RenderingProtocolRecords.writeExecutionDependency(dependencies, 0L, 900L, 200L,
                    200L);

            MemorySegment useIndices = writer.beginSection(
                    RenderingProtocolSection.m_use_indices,
                    RenderingProtocolRecordLayout.m_use_index_stride, 2L);
            useIndices.set(ValueLayout.JAVA_INT_UNALIGNED
                    .withOrder(java.nio.ByteOrder.LITTLE_ENDIAN), 0L, 0);
            useIndices.set(ValueLayout.JAVA_INT_UNALIGNED
                    .withOrder(java.nio.ByteOrder.LITTLE_ENDIAN), 4L, 1);

            MemorySegment streams = writer.beginSection(
                    RenderingProtocolSection.m_command_streams,
                    RenderingProtocolRecordLayout.m_command_stream_stride, 1L);
            RenderingProtocolRecords.writeCommandStream(streams, 0L, 0L, 8L);

            MemorySegment commandBytes = writer.beginSection(
                    RenderingProtocolSection.m_command_bytes, 1, 8L);
            for (long byteOffset = 0L; byteOffset < 8L; byteOffset++) {
                commandBytes.set(ValueLayout.JAVA_BYTE, byteOffset, (byte) 0x11);
            }

            MemorySegment resourceSlots = writer.beginSection(
                    RenderingProtocolSection.m_resource_slots,
                    RenderingProtocolRecordLayout.m_resource_slot_stride, 1L);
            RenderingProtocolRecords.writeResourceSlot(resourceSlots, 0L, resourceHandle,
                    resourceRange, 1, RenderingProtocolCode.m_view_kind_image_two_dimensional,
                    300L);

            MemorySegment bindingSlots = writer.beginSection(
                    RenderingProtocolSection.m_binding_slots,
                    RenderingProtocolRecordLayout.m_binding_slot_stride, 1L);
            RenderingProtocolRecords.writeSlotSelection(bindingSlots, 0L, 400L, 401L);

            MemorySegment pipelineSlots = writer.beginSection(
                    RenderingProtocolSection.m_pipeline_slots,
                    RenderingProtocolRecordLayout.m_pipeline_slot_stride, 1L);
            RenderingProtocolRecords.writeSlotSelection(pipelineSlots, 0L, 500L, 501L);

            MemorySegment envelope = writer.finish();
            byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
                envelopeBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return envelopeBytes;
        }
    }

    /**
     * @return byte[] Canonical create request with the runtime create and limit records
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static byte[] buildRuntimeCreateRequest() throws RenderingOperationException {
        RenderingRuntimeCreateInfo createInfo = new RenderingRuntimeCreateInfo(1L, 2L, 3L, 4L,
                5L, 6L, 7L, 8L, 9, 10, 4, 32, 3, 14, 256L, 65536L, 4096L,
                RenderingRuntimeCreateInfo.m_capability_dynamic_rendering
                        | RenderingRuntimeCreateInfo.m_capability_synchronization_two,
                1_000_000_000L, 64L, 1024L, 128L);
        BarriEww.Core.Rendering.Foundation.RenderingLimits limits =
                new BarriEww.Core.Rendering.Foundation.RenderingLimits(64, 4096, 8192, 8, 256,
                        65536L, 1_048_576L, 3, 4, 8, 6, 536_870_912L);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_target_byte_capacity, 8L);
            RenderingRequestWriter writer =
                    new RenderingRequestWriter(target, m_maximum_section_count);
            writer.writeHeader(1, 1L, null, 0L);
            MemorySegment create = writer.beginSection(
                    RenderingProtocolSection.m_runtime_create,
                    RenderingProtocolRecordLayout.m_runtime_create_stride, 1L);
            RenderingProtocolRecords.writeRuntimeCreate(create, 0L, createInfo);
            MemorySegment runtimeLimits = writer.beginSection(
                    RenderingProtocolSection.m_runtime_limits,
                    RenderingProtocolRecordLayout.m_runtime_limits_stride, 1L);
            RenderingProtocolRecords.writeRuntimeLimits(runtimeLimits, 0L, createInfo, limits);
            MemorySegment envelope = writer.finish();
            byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
            for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
                envelopeBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
            }
            return envelopeBytes;
        }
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
        BindingSlotDescription bindingSlot = new BindingSlotDescription("albedo", 0, 7, 1,
                DescriptorKind.COMBINED_IMAGE_SAMPLER, Set.of(ShaderStage.FRAGMENT),
                BindingFrequency.MATERIAL, true);
        BindingLayoutDescription bindingLayout = new BindingLayoutDescription(2L,
                List.of(bindingSlot), 64, Set.of(ShaderStage.VERTEX, ShaderStage.FRAGMENT));
        SamplerDescription sampler = new SamplerDescription(SamplerFilter.LINEAR,
                SamplerFilter.LINEAR, SamplerFilter.NEAREST, SamplerAddressMode.REPEAT,
                SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, 0.0f, 4.0f, 0.0f, 1.0f,
                false, false, CommandStreamCompareOperation.NEVER,
                SamplerBorderColor.TRANSPARENT_BLACK);
        MaterialRenderState renderState = new MaterialRenderState(MaterialClassification.OPAQUE,
                true, true, CommandStreamCompareOperation.LESS_OR_EQUAL, CommandStreamCullMode.BACK,
                CommandStreamFrontFace.COUNTER_CLOCKWISE);
        PipelineDescription pipeline = new PipelineDescription(List.of(
                new ShaderStageProgram(ShaderStage.VERTEX, "main", new byte[16]),
                new ShaderStageProgram(ShaderStage.FRAGMENT, "main", new byte[16])),
                3L, bindingLayout, 5L,
                new PipelineAttachmentDescription(
                        List.of(CommandStreamImageFormat.R8G8B8A8_UNORM),
                        CommandStreamImageFormat.D32_FLOAT, 1),
                renderState, PipelineBlendPreset.STRAIGHT_ALPHA,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST);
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

            MemorySegment materials = writer.beginSection(
                    RenderingProtocolSection.m_material_requests,
                    RenderingProtocolRecordLayout.m_material_request_stride, 1L);
            RenderingProtocolRecords.writeMaterialRequest(materials, 0L, 21L, uploadBuffer,
                    ResourceRange.createBufferRange(0L, 256L), 3L, 4L,
                    new RenderingProtocolRecords.IndexWindow(0, 1), 0, 0);

            MemorySegment materialsTextures = writer.beginSection(
                    RenderingProtocolSection.m_material_textures,
                    RenderingProtocolRecordLayout.m_material_texture_stride, 1L);
            RenderingProtocolRecords.writeMaterialTexture(materialsTextures, 0L, 5L, colorImage,
                    colorRange, 0, 7, RenderingProtocolCode.m_view_kind_image_two_dimensional,
                    0);

            MemorySegment samplers = writer.beginSection(
                    RenderingProtocolSection.m_samplers,
                    RenderingProtocolRecordLayout.m_sampler_stride, 1L);
            RenderingProtocolRecords.writeSampler(samplers, 0L, sampler);

            MemorySegment bindingLayouts = writer.beginSection(
                    RenderingProtocolSection.m_binding_layouts,
                    RenderingProtocolRecordLayout.m_binding_layout_stride, 1L);
            RenderingProtocolRecords.writeBindingLayout(bindingLayouts, 0L, 9L, bindingLayout,
                    new RenderingProtocolRecords.IndexWindow(0, 1));

            MemorySegment layoutBindings = writer.beginSection(
                    RenderingProtocolSection.m_layout_bindings,
                    RenderingProtocolRecordLayout.m_layout_binding_stride, 1L);
            RenderingProtocolRecords.writeLayoutBinding(layoutBindings, 0L, bindingSlot);

            MemorySegment pipelines = writer.beginSection(
                    RenderingProtocolSection.m_pipelines,
                    RenderingProtocolRecordLayout.m_pipeline_stride, 1L);
            RenderingProtocolRecords.writePipeline(pipelines, 0L, 31L, 0, pipeline, 0, 1, -1);

            MemorySegment shaderBlobs = writer.beginSection(
                    RenderingProtocolSection.m_shader_blobs,
                    RenderingProtocolRecordLayout.m_shader_blob_stride, 2L);
            RenderingProtocolRecords.writeShaderBlob(shaderBlobs, 0L,
                    m_vertex_shader_blob_offset, m_shader_blob_byte_count, 2L,
                    ShaderStage.VERTEX);
            RenderingProtocolRecords.writeShaderBlob(shaderBlobs,
                    RenderingProtocolRecordLayout.m_shader_blob_stride,
                    m_fragment_shader_blob_offset, m_shader_blob_byte_count, 2L,
                    ShaderStage.FRAGMENT);

            MemorySegment dataBytes = writer.beginSection(
                    RenderingProtocolSection.m_data_bytes, 1,
                    m_fragment_shader_blob_offset + m_shader_blob_byte_count);
            RenderingProtocolRecords.writeGraphOutputName(dataBytes, 0L, output);
            for (long byteOffset = m_upload_blob_offset;
                 byteOffset < m_upload_blob_offset + m_upload_byte_count; byteOffset++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset, m_upload_fill_byte);
            }
            for (long byteOffset = m_vertex_shader_blob_offset;
                 byteOffset < m_vertex_shader_blob_offset + m_shader_blob_byte_count;
                 byteOffset++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset, m_vertex_shader_fill_byte);
            }
            for (long byteOffset = m_fragment_shader_blob_offset;
                 byteOffset < m_fragment_shader_blob_offset + m_shader_blob_byte_count;
                 byteOffset++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset, m_fragment_shader_fill_byte);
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
