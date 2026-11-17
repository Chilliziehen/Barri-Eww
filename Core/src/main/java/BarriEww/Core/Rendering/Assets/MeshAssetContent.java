package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Scene.AxisAlignedBounds;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Decoded mesh content: source vertex and index bytes, the vertex stride, material slots, source
 * parts, local bounds and the registered geometry layout it was authored for.
 */
public final class MeshAssetContent implements AssetContent {
    private final byte[] m_vertex_bytes;
    private final byte[] m_index_bytes;
    private final int m_vertex_stride_bytes;
    private final List<AssetIdentifier> m_material_slots;
    private final List<MeshPart> m_parts;
    private final AxisAlignedBounds m_local_bounds;
    private final long m_geometry_layout_identifier;

    /**
     * @param byte[] vertexBytes Vertex bytes; length must be a multiple of the stride
     * @param byte[] indexBytes Index bytes; may be empty for generated geometry
     * @param int vertexStrideBytes Vertex stride; positive
     * @param List<AssetIdentifier> materialSlots Material slot identities
     * @param List<MeshPart> parts Source parts within the index range
     * @param AxisAlignedBounds localBounds Local-space bounds
     * @param long geometryLayoutIdentifier Registered geometry layout; positive
     * @throws IllegalArgumentException When the stride, parts or layout are invalid
     */
    public MeshAssetContent(byte[] vertexBytes, byte[] indexBytes, int vertexStrideBytes,
                            List<AssetIdentifier> materialSlots, List<MeshPart> parts,
                            AxisAlignedBounds localBounds, long geometryLayoutIdentifier) {
        Objects.requireNonNull(vertexBytes, "vertexBytes");
        Objects.requireNonNull(indexBytes, "indexBytes");
        if (vertexStrideBytes <= 0) {
            throw new IllegalArgumentException(
                    "vertexStrideBytes must be positive: " + vertexStrideBytes);
        }
        if (vertexBytes.length % vertexStrideBytes != 0) {
            throw new IllegalArgumentException(
                    "Vertex bytes are not a whole number of vertices");
        }
        if (geometryLayoutIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "geometryLayoutIdentifier must be positive: " + geometryLayoutIdentifier);
        }
        List<AssetIdentifier> copiedSlots = List.copyOf(
                Objects.requireNonNull(materialSlots, "materialSlots"));
        List<MeshPart> copiedParts = List.copyOf(Objects.requireNonNull(parts, "parts"));
        long indexCount = indexBytes.length / Integer.BYTES;
        for (MeshPart meshPart : copiedParts) {
            if (meshPart.getFirstIndex() + meshPart.getIndexCount() > indexCount
                    && !indexBytesIsEmpty(indexBytes)) {
                throw new IllegalArgumentException(
                        "Mesh part leaves the index range: " + meshPart);
            }
            if (meshPart.getMaterialSlotIndex() >= copiedSlots.size()) {
                throw new IllegalArgumentException(
                        "Mesh part names an unknown material slot: " + meshPart);
            }
        }
        m_vertex_bytes = vertexBytes.clone();
        m_index_bytes = indexBytes.clone();
        m_vertex_stride_bytes = vertexStrideBytes;
        m_material_slots = copiedSlots;
        m_parts = copiedParts;
        m_local_bounds = Objects.requireNonNull(localBounds, "localBounds");
        m_geometry_layout_identifier = geometryLayoutIdentifier;
    }

    private static boolean indexBytesIsEmpty(byte[] indexBytes) {
        return indexBytes.length == 0;
    }

    /**
     * @return AssetType Always MESH
     */
    @Override
    public AssetType getAssetType() {
        return AssetType.MESH;
    }

    /**
     * @return List<AssetIdentifier> Immutable material slot dependencies
     */
    @Override
    public List<AssetIdentifier> getDependencies() {
        return m_material_slots;
    }

    /**
     * @return byte[] Defensive copy of the vertex bytes
     */
    public byte[] getVertexBytes() {
        return m_vertex_bytes.clone();
    }

    /**
     * @return byte[] Defensive copy of the index bytes
     */
    public byte[] getIndexBytes() {
        return m_index_bytes.clone();
    }

    /**
     * @return int Vertex stride in bytes
     */
    public int getVertexStrideBytes() {
        return m_vertex_stride_bytes;
    }

    /**
     * @return List<AssetIdentifier> Immutable material slot identities
     */
    public List<AssetIdentifier> getMaterialSlots() {
        return m_material_slots;
    }

    /**
     * @return List<MeshPart> Immutable source parts
     */
    public List<MeshPart> getParts() {
        return m_parts;
    }

    /**
     * @return AxisAlignedBounds Local-space bounds
     */
    public AxisAlignedBounds getLocalBounds() {
        return m_local_bounds;
    }

    /**
     * @return long Registered geometry layout identity
     */
    public long getGeometryLayoutIdentifier() {
        return m_geometry_layout_identifier;
    }
}
