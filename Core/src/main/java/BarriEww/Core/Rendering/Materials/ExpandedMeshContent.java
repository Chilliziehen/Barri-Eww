package BarriEww.Core.Rendering.Materials;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable candidate value used inside one registration transaction.
 * Expanded vertex bytes of one mesh with their draw parts. It is an intermediate candidate, not a
 * new asset identity, and may be released once the upload bytes are copied or retained.
 */
public final class ExpandedMeshContent {
    private final byte[] m_vertex_bytes;
    private final List<MeshDrawPart> m_draw_parts;
    private final long m_vertex_count;
    private final int m_vertex_stride_bytes;

    /**
     * @param byte[] vertexBytes Expanded vertex bytes; length must equal count times stride
     * @param List<MeshDrawPart> drawParts Drawable ranges in source part order
     * @param long vertexCount Expanded vertex count; positive
     * @param int vertexStrideBytes Vertex stride; positive
     * @throws IllegalArgumentException When the stride, count or byte length is inconsistent
     */
    public ExpandedMeshContent(byte[] vertexBytes, List<MeshDrawPart> drawParts, long vertexCount,
                               int vertexStrideBytes) {
        Objects.requireNonNull(vertexBytes, "vertexBytes");
        if (vertexStrideBytes <= 0 || vertexCount <= 0L) {
            throw new IllegalArgumentException(
                    "Vertex stride and count must be positive");
        }
        long expectedByteCount = vertexCount * vertexStrideBytes;
        if (expectedByteCount != vertexBytes.length) {
            throw new IllegalArgumentException("Vertex bytes are inconsistent with count and"
                    + " stride: expected " + expectedByteCount + " but was "
                    + vertexBytes.length);
        }
        List<MeshDrawPart> copiedParts = List.copyOf(
                Objects.requireNonNull(drawParts, "drawParts"));
        for (MeshDrawPart drawPart : copiedParts) {
            if (drawPart.getFirstVertex() + drawPart.getVertexCount() > vertexCount) {
                throw new IllegalArgumentException(
                        "Draw part leaves the expanded vertex range: " + drawPart);
            }
        }
        m_vertex_bytes = vertexBytes.clone();
        m_draw_parts = copiedParts;
        m_vertex_count = vertexCount;
        m_vertex_stride_bytes = vertexStrideBytes;
    }

    /**
     * @return byte[] Defensive copy of the expanded vertex bytes
     */
    public byte[] getVertexBytes() {
        return m_vertex_bytes.clone();
    }

    /**
     * @return List<MeshDrawPart> Immutable drawable ranges
     */
    public List<MeshDrawPart> getDrawParts() {
        return m_draw_parts;
    }

    /**
     * @return long Expanded vertex count
     */
    public long getVertexCount() {
        return m_vertex_count;
    }

    /**
     * @return int Vertex stride in bytes
     */
    public int getVertexStrideBytes() {
        return m_vertex_stride_bytes;
    }
}
