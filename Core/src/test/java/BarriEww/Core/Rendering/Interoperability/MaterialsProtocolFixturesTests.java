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
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static boolean hasSection(byte[] envelopeBytes, int sectionType) {
        return sectionEntry(MemorySegment.ofArray(envelopeBytes), sectionType) >= 0L;
    }

    /** @return long Directory entry offset of that section, or -1 when the envelope lacks it */
    private static long sectionEntry(MemorySegment envelope, int sectionType) {
        /* Section directory entries are 32 bytes and start right after the 96-byte header. */
        for (int entryIndex = 0; entryIndex < 24; entryIndex++) {
            long entryOffset = 96L + (long) entryIndex * 32L;
            if (entryOffset + 32L > envelope.byteSize()) {
                return -1L;
            }
            if (envelope.get(m_int_layout, entryOffset) == sectionType) {
                return entryOffset;
            }
        }
        return -1L;
    }

    @Test
    void realizeFixtureTextureNamesAnImageTheFrameRequests() throws Exception {
        byte[] realizeBytes = MaterialsProtocolFixtures.buildRealizeRequest();
        MemorySegment envelope = MemorySegment.ofArray(realizeBytes);

        /* The device decoder refuses a frame whose material texture names a resource that was
           never requested, so the fixture's texture handle must be one of its request handles. */
        long textureEntry = sectionEntry(envelope, RenderingProtocolSection.m_material_textures);
        long requestEntry = sectionEntry(envelope, RenderingProtocolSection.m_resource_requests);
        assertTrue(textureEntry >= 0L, "realize fixture has no material texture section");
        assertTrue(requestEntry >= 0L, "realize fixture has no resource request section");
        long textureOffset = envelope.get(m_long_layout, textureEntry + 8L);
        long requestOffset = envelope.get(m_long_layout, requestEntry + 8L);
        long requestCount = envelope.get(m_long_layout, requestEntry + 16L);
        boolean isRequested = false;
        for (int requestIndex = 0; requestIndex < requestCount; requestIndex++) {
            /* A texture row keeps its handle at +8; a request row starts with its handle. */
            long textureHandle = textureOffset + 8L;
            long requestHandle = requestOffset + requestIndex * 96L;
            boolean isSameHandle = true;
            for (int byteIndex = 0; byteIndex < 24; byteIndex++) {
                isSameHandle &= realizeBytes[(int) (textureHandle + byteIndex)]
                        == realizeBytes[(int) (requestHandle + byteIndex)];
            }
            isRequested |= isSameHandle;
        }
        assertTrue(isRequested, "the material texture names an image the frame never requests");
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
