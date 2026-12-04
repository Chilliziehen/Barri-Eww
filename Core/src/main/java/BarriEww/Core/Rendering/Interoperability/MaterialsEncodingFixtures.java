package BarriEww.Core.Rendering.Interoperability;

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
 * a single combined image sampler, and one graphics pipeline that references both. It also owns the
 * three resource identities a material request needs, each with its own slot and generation so the
 * decoder's per-resource identity checks cannot collide.
 *
 * <p>Writing is split into the seven material sections plus the DATA_BYTES the shader blobs live in,
 * because a shader blob offset is relative to the realize request's DATA_BYTES.
 */
public final class MaterialsEncodingFixtures
        implements RenderingFrameRequestEncoder.MaterialSectionWriter {
    /** Registry every fixture handle belongs to. */
    public static final long m_registry_identifier = 7L;
    /** Slot index of the copied-from image. */
    public static final int m_source_image_slot = 0;
    /** Slot generation of the copied-from image; distinct per resource. */
    public static final long m_source_image_generation = 11L;
    /** Slot index of the copied-into image. */
    public static final int m_destination_image_slot = 1;
    /** Slot generation of the copied-into image; distinct per resource. */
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

    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private final byte[] m_vertex_module;
    private final byte[] m_fragment_module;

    /**
     * @param byte[] vertexModule Vertex SPIR-V module
     * @param byte[] fragmentModule Fragment SPIR-V module
     * @throws IllegalArgumentException When a module is empty or not 4-byte sized
     */
    public MaterialsEncodingFixtures(byte[] vertexModule, byte[] fragmentModule) {
        m_vertex_module = validatedModule(vertexModule, "vertexModule");
        m_fragment_module = validatedModule(fragmentModule, "fragmentModule");
    }

    /**
     * @return MaterialsEncodingFixtures The material built from the built-in composite shaders
     */
    public static MaterialsEncodingFixtures builtin() {
        return new MaterialsEncodingFixtures(BuiltinCompositeShaders.vertexModule(),
                BuiltinCompositeShaders.fragmentModule());
    }

    /**
     * @return ResourceHandle Handle of the copied-from image
     */
    public ResourceHandle sourceImageHandle() {
        return new ResourceHandle(m_registry_identifier, m_source_image_slot,
                m_source_image_generation, ResourceKind.IMAGE);
    }

    /**
     * @return ResourceHandle Handle of the copied-into image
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
     * Writes the five material sections this minimal material needs plus the DATA_BYTES that carry
     * both shader modules. Sections are written in ascending order, as the envelope requires:
     * material requests (26), binding layout (29), layout binding (30), pipeline (31),
     * shader blobs (32). DATA_BYTES is written by the encoder, with this material's modules first.
     *
     * @param RenderingRequestWriter writer Writer positioned on the realize envelope
     * @throws RenderingOperationException When a section cannot be opened
     */
    @Override
    public void writeMaterialSections(RenderingRequestWriter writer)
            throws RenderingOperationException {
        Objects.requireNonNull(writer, "writer");
        writeMaterialRequestSection(writer);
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
        section.set(m_int_layout, 96L, 0);
        section.set(m_int_layout, 100L, 0);
        section.set(m_int_layout, 104L, 0);
        section.set(m_int_layout, 108L, 0);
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
        section.set(m_int_layout, 36L, 3);
        section.set(m_int_layout, 40L, 1);
        section.set(m_int_layout, 44L, 1);
        section.set(m_int_layout, 48L, 0);
        section.set(m_int_layout, 52L, 0);
        /* State codes are 1-based on the wire: 1 = NEVER, even when depth testing is off. */
        section.set(m_int_layout, 56L, 1);
        section.set(m_int_layout, 60L, 1);
        section.set(m_int_layout, 64L, 1);
        section.set(m_int_layout, 68L, 0);
        section.set(m_int_layout, 72L, 0);
        section.set(m_int_layout, 76L, 0x3);
        /* One colour format: neutral code 1 (RGBA8), the host frame's own format. */
        section.set(m_int_layout, 80L, 1);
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

    private static byte[] validatedModule(byte[] module, String argumentName) {
        Objects.requireNonNull(module, argumentName);
        if (module.length == 0 || module.length % 4 != 0) {
            throw new IllegalArgumentException(
                    argumentName + " must be a non-empty 4-byte sized module: " + module.length);
        }
        return module.clone();
    }
}
