package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; one instance per exact asset content version.
 * Drawable representation of one mesh version: its logical handles, stride, counts and draw parts.
 * The first baseline has no index buffer because the representation is expanded vertex pulling.
 */
public final class MeshResourceMapping {
    private final ResourceHandle m_mesh_handle;
    private final ResourceHandle m_vertex_buffer_handle;
    private final ResourceHandle m_index_buffer_handle;
    private final int m_vertex_stride_bytes;
    private final long m_index_count;
    private final long m_vertex_count;
    private final List<MeshDrawPart> m_draw_parts;

    /**
     * @param ResourceHandle meshHandle MESH handle
     * @param ResourceHandle vertexBufferHandle BUFFER handle holding expanded vertices
     * @param ResourceHandle indexBufferHandle BUFFER handle, or null in the baseline
     * @param int vertexStrideBytes Vertex stride; positive
     * @param long indexCount Index count; non-negative and zero when no index buffer exists
     * @param long vertexCount Expanded vertex count; non-negative
     * @param List<MeshDrawPart> drawParts Draw parts inside the vertex range
     * @throws IllegalArgumentException When a handle kind, stride, count or part is invalid
     */
    public MeshResourceMapping(ResourceHandle meshHandle, ResourceHandle vertexBufferHandle,
                               ResourceHandle indexBufferHandle, int vertexStrideBytes,
                               long indexCount, long vertexCount,
                               List<MeshDrawPart> drawParts) {
        Objects.requireNonNull(meshHandle, "meshHandle");
        Objects.requireNonNull(vertexBufferHandle, "vertexBufferHandle");
        if (meshHandle.getResourceKind() != ResourceKind.MESH) {
            throw new IllegalArgumentException("meshHandle must be a MESH handle");
        }
        if (vertexBufferHandle.getResourceKind() != ResourceKind.BUFFER) {
            throw new IllegalArgumentException("vertexBufferHandle must be a BUFFER handle");
        }
        if (indexBufferHandle != null
                && indexBufferHandle.getResourceKind() != ResourceKind.BUFFER) {
            throw new IllegalArgumentException("indexBufferHandle must be a BUFFER handle");
        }
        if ((indexBufferHandle == null) != (indexCount == 0L)) {
            throw new IllegalArgumentException(
                    "indexCount must be zero exactly when no index buffer exists");
        }
        if (vertexStrideBytes <= 0 || indexCount < 0L || vertexCount < 0L) {
            throw new IllegalArgumentException("Stride must be positive and counts non-negative");
        }
        List<MeshDrawPart> copiedParts = List.copyOf(
                Objects.requireNonNull(drawParts, "drawParts"));
        for (MeshDrawPart drawPart : copiedParts) {
            if (drawPart.getFirstVertex() + drawPart.getVertexCount() > vertexCount) {
                throw new IllegalArgumentException(
                        "Draw part leaves the vertex range: " + drawPart);
            }
        }
        m_mesh_handle = meshHandle;
        m_vertex_buffer_handle = vertexBufferHandle;
        m_index_buffer_handle = indexBufferHandle;
        m_vertex_stride_bytes = vertexStrideBytes;
        m_index_count = indexCount;
        m_vertex_count = vertexCount;
        m_draw_parts = copiedParts;
    }

    /**
     * @return ResourceHandle MESH handle
     */
    public ResourceHandle getMeshHandle() {
        return m_mesh_handle;
    }

    /**
     * @return ResourceHandle BUFFER handle holding expanded vertices
     */
    public ResourceHandle getVertexBufferHandle() {
        return m_vertex_buffer_handle;
    }

    /**
     * @return ResourceHandle Index buffer handle, or null
     */
    public ResourceHandle getIndexBufferHandle() {
        return m_index_buffer_handle;
    }

    /**
     * @return int Vertex stride in bytes
     */
    public int getVertexStrideBytes() {
        return m_vertex_stride_bytes;
    }

    /**
     * @return long Index count
     */
    public long getIndexCount() {
        return m_index_count;
    }

    /**
     * @return long Expanded vertex count
     */
    public long getVertexCount() {
        return m_vertex_count;
    }

    /**
     * @return List<MeshDrawPart> Immutable drawable ranges
     */
    public List<MeshDrawPart> getDrawParts() {
        return m_draw_parts;
    }
}
