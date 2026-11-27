package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Verifies the material protocol fixtures are real envelopes carrying the material sections.
 */
class MaterialsProtocolFixturesTests {
    private static final ValueLayout.OfInt m_int_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static boolean hasSection(byte[] envelopeBytes, int sectionType) {
        MemorySegment envelope = MemorySegment.ofArray(envelopeBytes);
        /* Section directory entries are 32 bytes and start right after the 96-byte header. */
        for (int entryIndex = 0; entryIndex < 24; entryIndex++) {
            long entryOffset = 96L + (long) entryIndex * 32L;
            if (entryOffset + 32L > envelope.byteSize()) {
                return false;
            }
            if (envelope.get(m_int_layout, entryOffset) == sectionType) {
                return true;
            }
        }
        return false;
    }

    @Test
    void realizeFixtureCarriesEveryMaterialSection() throws Exception {
        byte[] realizeBytes = MaterialsProtocolFixtures.buildRealizeRequest();

        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_material_requests));
        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_binding_layouts));
        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_layout_bindings));
        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_pipelines));
        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_shader_blobs));
        assertTrue(hasSection(realizeBytes, RenderingProtocolSection.m_data_bytes));
    }

    @Test
    void enqueueFixtureNamesBothSlotLists() throws Exception {
        byte[] enqueueBytes = MaterialsProtocolFixtures.buildEnqueueRequest();

        assertTrue(hasSection(enqueueBytes, RenderingProtocolSection.m_binding_slots));
        assertTrue(hasSection(enqueueBytes, RenderingProtocolSection.m_pipeline_slots));
        assertEquals(1, MaterialsProtocolFixtures.pipelineSlots().size());
    }

    @Test
    void generatorWritesBothFixtures(@TempDir Path outputDirectory) throws Exception {
        MaterialsProtocolFixtures.main(new String[] {outputDirectory.toString()});

        assertTrue(Files.exists(outputDirectory.resolve(
                "MaterialsRealizationRequestVersionOne.bin")));
        assertTrue(Files.exists(outputDirectory.resolve(
                "MaterialsEnqueueRequestVersionOne.bin")));
        assertTrue(Files.size(outputDirectory.resolve(
                "MaterialsRealizationRequestVersionOne.bin")) > 1024L);
    }
}
