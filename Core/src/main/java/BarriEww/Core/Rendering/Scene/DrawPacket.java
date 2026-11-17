package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value owned by the task builder arena of one execution.
 * One drawable geometry chunk with its frozen material selection and sort keys. It holds no mutable
 * material object and no backend pipeline.
 */
public final class DrawPacket {
    private final long m_object_identifier;
    private final int m_geometry_part_index;
    private final ResourceHandle m_geometry_handle;
    private final long m_material_selection_identifier;
    private final long m_pipeline_compatibility_key;
    private final long m_object_parameter_byte_offset;
    private final long m_first_vertex;
    private final long m_vertex_count;
    private final int m_primitive_count;
    private final float m_view_depth;
    private final long m_stable_order_key;

    /**
     * @param long objectIdentifier Object identity; positive
     * @param int geometryPartIndex Geometry part index; non-negative
     * @param ResourceHandle geometryHandle MESH handle
     * @param long materialSelectionIdentifier Material selection; positive
     * @param long pipelineCompatibilityKey Pipeline compatibility key; ordering hint only
     * @param long objectParameterByteOffset Offset into the object parameter buffer; non-negative
     * @param long firstVertex First expanded vertex; non-negative
     * @param long vertexCount Vertex count; positive
     * @param int primitiveCount Primitive count; non-negative
     * @param float viewDepth View-space depth used by transparent ordering; finite
     * @param long stableOrderKey Stable tie-break key
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public DrawPacket(long objectIdentifier, int geometryPartIndex,
                      ResourceHandle geometryHandle, long materialSelectionIdentifier,
                      long pipelineCompatibilityKey, long objectParameterByteOffset,
                      long firstVertex, long vertexCount, int primitiveCount, float viewDepth,
                      long stableOrderKey) {
        if (objectIdentifier <= 0L || materialSelectionIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Object identity and material selection must be positive");
        }
        if (geometryPartIndex < 0 || objectParameterByteOffset < 0L || firstVertex < 0L
                || vertexCount <= 0L || primitiveCount < 0) {
            throw new IllegalArgumentException("Draw packet indices and counts are out of range");
        }
        if (!Float.isFinite(viewDepth)) {
            throw new IllegalArgumentException("viewDepth must be finite: " + viewDepth);
        }
        if (Objects.requireNonNull(geometryHandle, "geometryHandle").getResourceKind()
                != ResourceKind.MESH) {
            throw new IllegalArgumentException("Draw packets address MESH handles");
        }
        m_object_identifier = objectIdentifier;
        m_geometry_part_index = geometryPartIndex;
        m_geometry_handle = geometryHandle;
        m_material_selection_identifier = materialSelectionIdentifier;
        m_pipeline_compatibility_key = pipelineCompatibilityKey;
        m_object_parameter_byte_offset = objectParameterByteOffset;
        m_first_vertex = firstVertex;
        m_vertex_count = vertexCount;
        m_primitive_count = primitiveCount;
        m_view_depth = viewDepth;
        m_stable_order_key = stableOrderKey;
    }

    /**
     * @return long Object identity
     */
    public long getObjectIdentifier() {
        return m_object_identifier;
    }

    /**
     * @return int Geometry part index
     */
    public int getGeometryPartIndex() {
        return m_geometry_part_index;
    }

    /**
     * @return ResourceHandle MESH handle
     */
    public ResourceHandle getGeometryHandle() {
        return m_geometry_handle;
    }

    /**
     * @return long Material selection identity
     */
    public long getMaterialSelectionIdentifier() {
        return m_material_selection_identifier;
    }

    /**
     * @return long Pipeline compatibility key; ordering hint only
     */
    public long getPipelineCompatibilityKey() {
        return m_pipeline_compatibility_key;
    }

    /**
     * @return long Offset into the object parameter buffer
     */
    public long getObjectParameterByteOffset() {
        return m_object_parameter_byte_offset;
    }

    /**
     * @return long First expanded vertex
     */
    public long getFirstVertex() {
        return m_first_vertex;
    }

    /**
     * @return long Vertex count
     */
    public long getVertexCount() {
        return m_vertex_count;
    }

    /**
     * @return int Primitive count
     */
    public int getPrimitiveCount() {
        return m_primitive_count;
    }

    /**
     * @return float View-space depth
     */
    public float getViewDepth() {
        return m_view_depth;
    }

    /**
     * @return long Stable tie-break key
     */
    public long getStableOrderKey() {
        return m_stable_order_key;
    }
}
