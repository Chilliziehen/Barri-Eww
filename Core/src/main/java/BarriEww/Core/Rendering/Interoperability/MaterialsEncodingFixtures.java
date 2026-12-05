package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable after construction; one instance describes one minimal material.
 * Material the composite draw needs: the two built-in SPIR-V modules, one descriptor-set layout with
 * a single combined image sampler, one graphics pipeline that references it, and one material
 * request whose single texture is the sampled source image. It also owns the three resource
 * identities a material request needs, each with its own slot and generation so the decoder's
 * per-resource identity checks cannot collide.
 *
 * <p>Writing covers the seven material sections (26–32); the DATA_BYTES the shader blobs live in are
 * written by the encoder, because a shader blob offset is relative to the realize request's
 * DATA_BYTES.
 */
public final class MaterialsEncodingFixtures
        implements RenderingFrameRequestEncoder.MaterialSectionWriter {
    /** Registry every fixture handle belongs to. */
    public static final long m_registry_identifier = 7L;
    /** Slot index of the sampled-from image. */
    public static final int m_source_image_slot = 0;
    /** Slot generation of the sampled-from image; distinct per resource. */
    public static final long m_source_image_generation = 11L;
    /** Slot index of the drawn-into image. */
    public static final int m_destination_image_slot = 1;
    /** Slot generation of the drawn-into image; distinct per resource. */
    public static final long m_destination_image_generation = 12L;
    /** Slot index of the parameter buffer the material request points at. */
    public static final int m_parameter_buffer_slot = 2;
    /** Slot generation of that parameter buffer; distinct per resource. */
    public static final long m_parameter_buffer_generation = 13L;
    /** Selection identity the material request carries. */
    public static final long m_selection_identifier = 61L;
    /** Shader version of both stages. */
    public static final long m_shader_version = 1L;
    /** Interface version of the material and its layout. */
    public static final long m_interface_version = 1L;
    /** Identity of the single binding layout. */
    public static final long m_binding_layout_identifier = 71L;
    /** Identity of the single graphics pipeline. */
    public static final long m_pipeline_identifier = 81L;
    /** Byte size of the parameter buffer the request references. */
    public static final long m_parameter_byte_size = 4L;
    /**
     * Fragment stage bit of a layout binding. The wire uses its own stage codes (1 vertex,
     * 2 fragment, 4 compute), not the Vulkan shader-stage bits.
     */
    public static final int m_fragment_stage_mask = 2;
    /** Identity of the single texture channel (the composite source). */
    public static final long m_channel_identifier = 51L;
    /** Neutral image format code of R8G8B8A8, the default colour attachment of the pipeline. */
    public static final int m_rgba8_format_code = 1;

    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private final byte[] m_vertex_module;
    private final byte[] m_fragment_module;
    private final ResourceHandle m_sampled_image_handle;
    private final int m_colour_format_code;

    /**
     * @param byte[] vertexModule Vertex SPIR-V module
     * @param byte[] fragmentModule Fragment SPIR-V module
     * @throws IllegalArgumentException When a module is empty or not 4-byte sized
     */
    public MaterialsEncodingFixtures(byte[] vertexModule, byte[] fragmentModule) {
        this(vertexModule, fragmentModule, sourceImageHandle(), m_rgba8_format_code);
    }

    /**
     * @param byte[] vertexModule Vertex SPIR-V module
     * @param byte[] fragmentModule Fragment SPIR-V module
     * @param ResourceHandle sampledImage Image the material's single texture samples
     * @param int colourFormatCode Neutral format code of the pipeline's colour attachment
     * @throws IllegalArgumentException When a module is empty or not 4-byte sized
     */
    public MaterialsEncodingFixtures(byte[] vertexModule, byte[] fragmentModule,
                                     ResourceHandle sampledImage, int colourFormatCode) {
        m_vertex_module = validatedModule(vertexModule, "vertexModule");
        m_fragment_module = validatedModule(fragmentModule, "fragmentModule");
        m_sampled_image_handle = Objects.requireNonNull(sampledImage, "sampledImage");
        if (colourFormatCode <= 0) {
            throw new IllegalArgumentException(
                    "colourFormatCode must be a neutral format code: " + colourFormatCode);
        }
        m_colour_format_code = colourFormatCode;
    }

    /**
     * @return MaterialsEncodingFixtures The material built from the built-in composite shaders
     */
    public static MaterialsEncodingFixtures builtin() {
        return new MaterialsEncodingFixtures(BuiltinCompositeShaders.vertexModule(),
                BuiltinCompositeShaders.fragmentModule());
    }

    /**
     * @param ResourceHandle sampledImage Image the material's single texture samples
     * @param int colourFormatCode Neutral format code of the pipeline's colour attachment
     * @return MaterialsEncodingFixtures The built-in composite material bound to that image
     */
    public static MaterialsEncodingFixtures builtin(ResourceHandle sampledImage,
                                                    int colourFormatCode) {
        return new MaterialsEncodingFixtures(BuiltinCompositeShaders.vertexModule(),
                BuiltinCompositeShaders.fragmentModule(), sampledImage, colourFormatCode);
    }

    /**
     * @return ResourceHandle Handle of the sampled-from image
     */
    public static ResourceHandle sourceImageHandle() {
        return new ResourceHandle(m_registry_identifier, m_source_image_slot,
                m_source_image_generation, ResourceKind.IMAGE);
    }

    /**
     * @return ResourceHandle Handle of the drawn-into image
     */
    public ResourceHandle destinationImageHandle() {
        return new ResourceHandle(m_registry_identifier, m_destination_image_slot,
                m_destination_image_generation, ResourceKind.IMAGE);
    }

    /**
     * @return ResourceHandle Handle of the parameter buffer the material request reference points at
     */
    public ResourceHandle parameterBufferHandle() {
        return new ResourceHandle(m_registry_identifier, m_parameter_buffer_slot,
                m_parameter_buffer_generation, ResourceKind.BUFFER);
    }

    /**
     * @return ResourceHandle Handle of the image the material's single texture samples
     */
    public ResourceHandle sampledImageHandle() {
        return m_sampled_image_handle;
    }

    /**
     * @return byte[] Vertex module of this material
     */
    public byte[] getVertexModule() {
        return m_vertex_module.clone();
    }

    /**
     * @return byte[] Fragment module of this material
     */
    public byte[] getFragmentModule() {
        return m_fragment_module.clone();
    }

    /**
     * @note ThreadSafety: Not thread-safe; writes into the caller's request envelope.
     * Writes the seven material sections this material needs. Sections are written in ascending
     * order, as the envelope requires: material requests (26), material textures (27), samplers (28),
     * binding layout (29), layout binding (30), pipeline (31), shader blobs (32). DATA_BYTES is
     * written by the encoder, with this material's modules first.
     *
     * @param RenderingRequestWriter writer Writer positioned on the realize envelope
     * @throws RenderingOperationException When a section cannot be opened
     */
    @Override
    public void writeMaterialSections(RenderingRequestWriter writer)
            throws RenderingOperationException {
        Objects.requireNonNull(writer, "writer");
        writeMaterialRequestSection(writer);
        writeMaterialTextureSection(writer);
        writeSamplerSection(writer);
        writeBindingLayoutSection(writer);
        writeLayoutBindingSection(writer);
        writePipelineSection(writer);
        writeShaderBlobSection(writer);
    }

    private void writeMaterialRequestSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_material_requests,
                128, 1);
        section.set(m_long_layout, 0L, m_selection_identifier);
        /* kind 2 = BUFFER; an image code here would make the parameter look like another image. */
        writeHandle(section, 8L, parameterBufferHandle(), 2);
        writeRange(section, 40L, m_parameter_byte_size);
        section.set(m_long_layout, 80L, m_shader_version);
        section.set(m_long_layout, 88L, m_interface_version);
        /* One texture, the first row of the material texture section. */
        section.set(m_int_layout, 96L, 0);
        section.set(m_int_layout, 100L, 1);
        section.set(m_int_layout, 104L, 0);
        section.set(m_int_layout, 108L, 0);
    }

    private void writeMaterialTextureSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_material_textures,
                96, 1);
        section.set(m_long_layout, 0L, m_channel_identifier);
        /* kind 1 = IMAGE: the sampled source image, whole range, two-dimensional view. */
        writeHandle(section, 8L, m_sampled_image_handle, 1);
        writeImageRange(section, 40L);
        section.set(m_int_layout, 80L, 0);
        section.set(m_int_layout, 84L, 0);
        section.set(m_int_layout, 88L, 3);
        section.set(m_int_layout, 92L, 0);
    }

    private void writeSamplerSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_samplers, 64, 1);
        /* Linear min/mag, nearest mip, clamp to edge on every axis, no comparison, base level. */
        section.set(m_int_layout, 0L, 2);
        section.set(m_int_layout, 4L, 2);
        section.set(m_int_layout, 8L, 1);
        section.set(m_int_layout, 12L, 3);
        section.set(m_int_layout, 16L, 3);
        section.set(m_int_layout, 20L, 3);
        section.set(m_int_layout, 24L, 0);
        section.set(m_int_layout, 28L, 1);
        section.set(m_int_layout, 32L, 0);
        section.set(m_int_layout, 36L, 0);
        section.set(m_int_layout, 40L, 0);
        section.set(m_int_layout, 44L, 0x3F800000);
        section.set(m_int_layout, 48L, 0);
        section.set(m_int_layout, 52L, 1);
        section.set(m_long_layout, 56L, 0L);
    }

    private void writeBindingLayoutSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_binding_layouts,
                32, 1);
        section.set(m_long_layout, 0L, m_binding_layout_identifier);
        section.set(m_long_layout, 8L, m_interface_version);
        section.set(m_int_layout, 16L, 0);
        section.set(m_int_layout, 20L, 1);
        section.set(m_int_layout, 24L, 0);
        section.set(m_int_layout, 28L, 0);
    }

    private void writeLayoutBindingSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_layout_bindings,
                32, 1);
        section.set(m_int_layout, 0L, 0);
        section.set(m_int_layout, 4L, 0);
        /* 2 = COMBINED_IMAGE_SAMPLER, 4 = MATERIAL frequency, flags 0 (not optional). */
        section.set(m_int_layout, 8L, 2);
        section.set(m_int_layout, 12L, 1);
        section.set(m_int_layout, 16L, m_fragment_stage_mask);
        section.set(m_int_layout, 20L, 4);
        section.set(m_int_layout, 24L, 0);
        section.set(m_int_layout, 28L, 0);
    }

    private void writePipelineSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_pipelines, 160, 1);
        section.set(m_long_layout, 0L, m_pipeline_identifier);
        section.set(m_long_layout, 8L, m_shader_version);
        section.set(m_int_layout, 16L, 0);
        section.set(m_int_layout, 20L, 1);
        section.set(m_int_layout, 24L, 0);
        section.set(m_int_layout, 28L, 1);
        /* Graphics pipelines carry the "unused" sentinel in the compute slot. */
        section.set(m_int_layout, 32L, -1);
        /* Raster state comes from the neutral catalogs, never from literals: the wire codes are
           one-based, so a literal 3 here once named LINE_STRIP and drew the triangle as lines. */
        section.set(m_int_layout, 36L,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST.rawTopologyValue());
        section.set(m_int_layout, 40L, CommandStreamCullMode.NONE.rawCullModeValue());
        section.set(m_int_layout, 44L,
                CommandStreamFrontFace.COUNTER_CLOCKWISE.rawFrontFaceValue());
        section.set(m_int_layout, 48L, 0);
        section.set(m_int_layout, 52L, 0);
        section.set(m_int_layout, 56L,
                CommandStreamCompareOperation.NEVER.rawCompareOperationValue());
        section.set(m_int_layout, 60L, 1);
        section.set(m_int_layout, 64L, 1);
        section.set(m_int_layout, 68L, 0);
        section.set(m_int_layout, 72L, 0);
        section.set(m_int_layout, 76L, 0x3);
        /* One colour attachment: the format of the image the pipeline draws into. */
        section.set(m_int_layout, 80L, m_colour_format_code);
        /* Blend preset 0 = disabled; the wire needs an assigned preset even when blending is off. */
        section.set(m_int_layout, 112L, 0);
        /* 1 = vertex pulling: the viewport triangle reads no vertex buffer. */
        section.set(m_int_layout, 144L, 1);
    }

    private void writeShaderBlobSection(RenderingRequestWriter writer)
            throws RenderingOperationException {
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_shader_blobs, 32, 2);
        section.set(m_long_layout, 0L, 0L);
        section.set(m_long_layout, 8L, (long) m_vertex_module.length);
        section.set(m_long_layout, 16L, 1L);
        section.set(m_int_layout, 24L, 0x1);
        long fragmentOffset = m_vertex_module.length;
        section.set(m_long_layout, 32L, fragmentOffset);
        section.set(m_long_layout, 40L, (long) m_fragment_module.length);
        section.set(m_long_layout, 48L, 1L);
        /* Wire stage codes again: 1 vertex, 2 fragment (not the Vulkan shader-stage bits). */
        section.set(m_int_layout, 56L, 2);
    }

    @Override
    public java.util.List<byte[]> moduleBytes() {
        return java.util.List.of(m_vertex_module.clone(), m_fragment_module.clone());
    }

    /**
     * @return List<SlotSelection> Pipeline slots this material provides, in bind order; the plan
     *         names the pipeline record by identity
     */
    public List<SlotSelection> pipelineSlots() {
        return List.of(new SlotSelection(m_selection_identifier, m_pipeline_identifier));
    }

    /**
     * @return List<SlotSelection> Binding slots this material provides, in bind order; the plan
     *         names the binding layout record by identity
     */
    public List<SlotSelection> bindingSlots() {
        return List.of(new SlotSelection(m_selection_identifier, m_binding_layout_identifier));
    }

    private static void writeHandle(MemorySegment section, long offset, ResourceHandle handle,
                                    int kindCode) {
        section.set(m_long_layout, offset, handle.getRegistryIdentifier());
        section.set(m_int_layout, offset + 8L, handle.getSlotIndex());
        section.set(m_int_layout, offset + 12L, kindCode);
        section.set(m_long_layout, offset + 16L, handle.getSlotGeneration());
    }

    /** Writes one BUFFER_BYTES range: kind 1, image coordinates zero, byte window at +24/+32. */
    private static void writeRange(MemorySegment section, long offset, long byteSize) {
        section.set(m_int_layout, offset, 1);
        section.set(m_int_layout, offset + 4L, 0);
        section.set(m_int_layout, offset + 8L, 0);
        section.set(m_int_layout, offset + 12L, 0);
        section.set(m_int_layout, offset + 16L, 0);
        section.set(m_int_layout, offset + 20L, 0);
        section.set(m_long_layout, offset + 24L, 0L);
        section.set(m_long_layout, offset + 32L, byteSize);
    }

    /** Writes one IMAGE_SUBRESOURCES range: kind 2, colour aspect, mip 0, layer 0, one each. */
    private static void writeImageRange(MemorySegment section, long offset) {
        section.set(m_int_layout, offset, 2);
        section.set(m_int_layout, offset + 4L, 1);
        section.set(m_int_layout, offset + 8L, 0);
        section.set(m_int_layout, offset + 12L, 1);
        section.set(m_int_layout, offset + 16L, 0);
        section.set(m_int_layout, offset + 20L, 1);
        section.set(m_long_layout, offset + 24L, 0L);
        section.set(m_long_layout, offset + 32L, 0L);
    }

    private static byte[] validatedModule(byte[] module, String argumentName) {
        Objects.requireNonNull(module, argumentName);
        if (module.length == 0 || module.length % 4 != 0) {
            throw new IllegalArgumentException(
                    argumentName + " must be a non-empty 4-byte sized module: " + module.length);
        }
        return module.clone();
    }
}
