package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Verifies the minimal composite material is written with the pinned layout, distinct resource
 * identities and shader offsets that address the written module bytes.
 */
class MaterialsEncodingFixturesTests {
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    @Test
    void everyResourceUsesItsOwnSlotAndGeneration() {
        MaterialsEncodingFixtures fixtures = MaterialsEncodingFixtures.builtin();

        assertEquals(MaterialsEncodingFixtures.m_source_image_slot,
                fixtures.sourceImageHandle().getSlotIndex());
        assertEquals(MaterialsEncodingFixtures.m_destination_image_slot,
                fixtures.destinationImageHandle().getSlotIndex());
        assertEquals(MaterialsEncodingFixtures.m_parameter_buffer_slot,
                fixtures.parameterBufferHandle().getSlotIndex());
        assertNotEquals(fixtures.sourceImageHandle().getSlotGeneration(),
                fixtures.destinationImageHandle().getSlotGeneration());
        assertNotEquals(fixtures.destinationImageHandle().getSlotGeneration(),
                fixtures.parameterBufferHandle().getSlotGeneration());
        assertNotEquals(fixtures.sourceImageHandle().getSlotGeneration(),
                fixtures.parameterBufferHandle().getSlotGeneration());
        assertEquals(1L, fixtures.pipelineSlots().size());
        assertEquals(MaterialsEncodingFixtures.m_selection_identifier,
                fixtures.pipelineSlots().get(0).getSelectionIdentifier());
        assertEquals(MaterialsEncodingFixtures.m_pipeline_identifier,
                fixtures.pipelineSlots().get(0).getPlanIdentifier());
        assertEquals(1L, fixtures.bindingSlots().size());
        assertEquals(MaterialsEncodingFixtures.m_selection_identifier,
                fixtures.bindingSlots().get(0).getSelectionIdentifier());
        assertEquals(MaterialsEncodingFixtures.m_binding_layout_identifier,
                fixtures.bindingSlots().get(0).getPlanIdentifier());
    }

    @Test
    void moduleAccessorsReturnTheModulesAndRejectBrokenOnes() {
        MaterialsEncodingFixtures fixtures = MaterialsEncodingFixtures.builtin();

        assertEquals(0x07230203L, firstWordOf(fixtures.getVertexModule()));
        assertEquals(0x07230203L, firstWordOf(fixtures.getFragmentModule()));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialsEncodingFixtures(new byte[0], new byte[4]));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialsEncodingFixtures(new byte[4], new byte[6]));
    }

    @Test
    void materialSectionsCarryThePinnedFields() throws Exception {
        MaterialsEncodingFixtures fixtures = MaterialsEncodingFixtures.builtin();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(1 << 20, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target, 24);
            writer.writeHeader(RenderingFrameRequestEncoder.m_operation_realize, 1L,
                    new BarriEww.Core.Rendering.Foundation.ExecutionIdentity(61L, 1L, 1L, 0L), 0L);
            fixtures.writeMaterialSections(writer);
            MemorySegment envelope = writer.finish();

            MemorySegment material = section(writer, envelope,
                    RenderingProtocolSection.m_material_requests, 128L, 1L);
            assertEquals(MaterialsEncodingFixtures.m_selection_identifier,
                    material.get(m_long_layout, 0L));
            assertEquals(MaterialsEncodingFixtures.m_registry_identifier,
                    material.get(m_long_layout, 8L));
            assertEquals(MaterialsEncodingFixtures.m_parameter_buffer_slot,
                    material.get(m_int_layout, 16L));
            assertEquals(MaterialsEncodingFixtures.m_parameter_buffer_generation,
                    material.get(m_long_layout, 24L));
            /* The parameter range starts at +40; its byte length sits at +32 inside that record. */
            assertEquals(1, material.get(m_int_layout, 40L));
            assertEquals(MaterialsEncodingFixtures.m_parameter_byte_size,
                    material.get(m_long_layout, 72L));
            assertEquals(MaterialsEncodingFixtures.m_shader_version,
                    material.get(m_long_layout, 80L));

            MemorySegment binding = section(writer, envelope,
                    RenderingProtocolSection.m_layout_bindings, 32L, 1L);
            assertEquals(2, binding.get(m_int_layout, 8L));
            assertEquals(1, binding.get(m_int_layout, 12L));
            assertEquals(MaterialsEncodingFixtures.m_fragment_stage_mask,
                    binding.get(m_int_layout, 16L));
            assertEquals(4, binding.get(m_int_layout, 20L));

            MemorySegment pipeline = section(writer, envelope,
                    RenderingProtocolSection.m_pipelines, 160L, 1L);
            assertEquals(MaterialsEncodingFixtures.m_pipeline_identifier,
                    pipeline.get(m_long_layout, 0L));
            assertEquals(0, pipeline.get(m_int_layout, 24L));
            assertEquals(1, pipeline.get(m_int_layout, 28L));
            assertEquals(1, pipeline.get(m_int_layout, 60L));
            assertEquals(1, pipeline.get(m_int_layout, 80L));
            /* Raster state follows the neutral catalogs: the draw is a triangle list that culls
               nothing and compares no depth. A wrong code still decodes, it just draws nothing. */
            assertEquals(CommandStreamPrimitiveTopology.TRIANGLE_LIST.rawTopologyValue(),
                    pipeline.get(m_int_layout, 36L));
            assertEquals(CommandStreamCullMode.NONE.rawCullModeValue(),
                    pipeline.get(m_int_layout, 40L));
            assertEquals(CommandStreamFrontFace.COUNTER_CLOCKWISE.rawFrontFaceValue(),
                    pipeline.get(m_int_layout, 44L));
            assertEquals(CommandStreamCompareOperation.NEVER.rawCompareOperationValue(),
                    pipeline.get(m_int_layout, 56L));

            MemorySegment blobs = section(writer, envelope,
                    RenderingProtocolSection.m_shader_blobs, 32L, 2L);
            assertEquals(0L, blobs.get(m_long_layout, 0L));
            long vertexByteCount = blobs.get(m_long_layout, 8L);
            long fragmentOffset = blobs.get(m_long_layout, 32L);
            long fragmentByteCount = blobs.get(m_long_layout, 40L);
            assertEquals(vertexByteCount, fragmentOffset);
            /* Module bytes travel through the encoder's DATA_BYTES, in module order. */
            java.util.List<byte[]> modules = fixtures.moduleBytes();
            assertEquals(2, modules.size());
            assertEquals(vertexByteCount, modules.get(0).length);
            assertEquals(fragmentByteCount, modules.get(1).length);
            assertEquals(0x07230203L, firstWordOf(modules.get(0)));
            assertEquals(0x07230203L, firstWordOf(modules.get(1)));
        }
    }

    private static long firstWordOf(byte[] moduleBytes) {
        return (moduleBytes[0] & 0xFFL) | (moduleBytes[1] & 0xFFL) << 8
                | (moduleBytes[2] & 0xFFL) << 16 | (moduleBytes[3] & 0xFFL) << 24;
    }

    private static long firstWord(MemorySegment bytes, long offset) {
        return (bytes.get(ValueLayout.JAVA_BYTE, offset) & 0xFFL)
                | (bytes.get(ValueLayout.JAVA_BYTE, offset + 1L) & 0xFFL) << 8
                | (bytes.get(ValueLayout.JAVA_BYTE, offset + 2L) & 0xFFL) << 16
                | (bytes.get(ValueLayout.JAVA_BYTE, offset + 3L) & 0xFFL) << 24;
    }

    /** Locates one section payload inside a finished envelope (entries are 32 bytes each). */
    private static MemorySegment section(RenderingRequestWriter writer, MemorySegment envelope,
                                         int sectionType, long expectedStride,
                                         long expectedElementCount) {
        long sectionCount = envelope.get(m_long_layout, 64L) == 0L
                ? envelope.get(m_long_layout, 72L) : envelope.get(m_long_layout, 64L);
        for (long entryIndex = 0L; entryIndex < sectionCount; entryIndex++) {
            long entryOffset =
                    RenderingRequestWriter.m_header_byte_size + entryIndex * 32L;
            if (envelope.get(m_int_layout, entryOffset) != sectionType) {
                continue;
            }
            assertEquals(expectedStride, envelope.get(m_int_layout, entryOffset + 4L));
            assertEquals(expectedElementCount, envelope.get(m_long_layout, entryOffset + 16L));
            long payloadOffset = envelope.get(m_long_layout, entryOffset + 8L);
            return envelope.asSlice(payloadOffset);
        }
        throw new AssertionError("section " + sectionType + " was not written");
    }
}
