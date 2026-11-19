package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import org.junit.jupiter.api.Test;

/** Unit tests for expanded mesh content and mesh resource mapping. */
class MeshMappingTests {

    private static final ResourceHandle m_mesh_handle =
            new ResourceHandle(211L, 0, 1L, ResourceKind.MESH);
    private static final ResourceHandle m_vertex_handle =
            new ResourceHandle(211L, 1, 1L, ResourceKind.BUFFER);
    private static final ResourceHandle m_index_handle =
            new ResourceHandle(211L, 2, 1L, ResourceKind.BUFFER);

    @Test
    void expandedContentChecksStrideCountAndParts() {
        byte[] vertexBytes = new byte[96];
        ExpandedMeshContent content = new ExpandedMeshContent(vertexBytes,
                java.util.List.of(new MeshDrawPart(0L, 2L, 0)), 2L, 48);
        vertexBytes[0] = 9;

        assertEquals(2L, content.getVertexCount());
        assertEquals(48, content.getVertexStrideBytes());
        assertEquals(1, content.getDrawParts().size());
        assertEquals(0, content.getVertexBytes()[0]);

        assertThrows(IllegalArgumentException.class, () -> new ExpandedMeshContent(new byte[48],
                java.util.List.of(), 2L, 48));
        assertThrows(IllegalArgumentException.class, () -> new ExpandedMeshContent(new byte[96],
                java.util.List.of(), 2L, 0));
        assertThrows(IllegalArgumentException.class, () -> new ExpandedMeshContent(new byte[96],
                java.util.List.of(new MeshDrawPart(1L, 2L, 0)), 2L, 48));
    }

    @Test
    void mappingValidatesKindsCountsAndParts() {
        MeshResourceMapping mapping = new MeshResourceMapping(m_mesh_handle, m_vertex_handle, null,
                48, 0L, 2L, java.util.List.of(new MeshDrawPart(0L, 2L, 0)));

        assertEquals(m_mesh_handle, mapping.getMeshHandle());
        assertEquals(m_vertex_handle, mapping.getVertexBufferHandle());
        assertNull(mapping.getIndexBufferHandle());
        assertEquals(48, mapping.getVertexStrideBytes());
        assertEquals(0L, mapping.getIndexCount());
        assertEquals(2L, mapping.getVertexCount());
        assertEquals(1, mapping.getDrawParts().size());

        MeshResourceMapping indexedMapping = new MeshResourceMapping(m_mesh_handle,
                m_vertex_handle, m_index_handle, 48, 6L, 2L, java.util.List.of());
        assertEquals(6L, indexedMapping.getIndexCount());

        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_vertex_handle,
                m_vertex_handle, null, 48, 0L, 2L, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_mesh_handle,
                m_mesh_handle, null, 48, 0L, 2L, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_mesh_handle,
                m_vertex_handle, m_index_handle, 48, 0L, 2L, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_mesh_handle,
                m_vertex_handle, null, 48, 6L, 2L, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_mesh_handle,
                m_vertex_handle, null, 0, 0L, 2L, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MeshResourceMapping(m_mesh_handle,
                m_vertex_handle, null, 48, 0L, 2L,
                java.util.List.of(new MeshDrawPart(1L, 2L, 0))));
    }
}
