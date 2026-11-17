package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Materials.MaterialInstance;
import BarriEww.Core.Rendering.Materials.MaterialObjectOverrides;
import BarriEww.Core.Rendering.Materials.MeshDrawPart;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One frozen draw fact of a scene object. It borrows handles only and never retains a host entity
 * for worker threads.
 */
public final class RenderObjectSnapshot {
    private final long m_object_identifier;
    private final ResourceHandle m_geometry_handle;
    private final ResourceHandle m_material_handle;
    private final MatrixFourByFour m_object_to_world;
    private final MatrixFourByFour m_previous_object_to_world;
    private final AxisAlignedBounds m_world_bounds;
    private final long m_visibility_mask;
    private final boolean m_casts_shadow;
    private final boolean m_is_transparent;
    private final int m_geometry_part_index;
    private final int m_material_slot_index;
    private final MaterialInstance m_material_instance;
    private final MaterialObjectOverrides m_material_overrides;
    private final long m_object_data_version;
    private final MeshDrawPart m_geometry_draw_part;

    /**
     * @param long objectIdentifier Stable object identity; positive
     * @param ResourceHandle geometryHandle MESH handle
     * @param ResourceHandle materialHandle MATERIAL handle
     * @param MatrixFourByFour objectToWorld Current transform
     * @param MatrixFourByFour previousObjectToWorld Previous transform from the same capture
     * @param AxisAlignedBounds worldBounds World bounds of this object
     * @param long visibilityMask Layer mask
     * @param boolean castsShadow Whether the object casts shadows
     * @param boolean isTransparent Whether the object is transparent
     * @param int geometryPartIndex Geometry part index; non-negative
     * @param int materialSlotIndex Material slot index; non-negative
     * @param MaterialInstance materialInstance Instance overrides, or null for the base material
     * @param MaterialObjectOverrides materialOverrides Object overrides, or null
     * @param long objectDataVersion Object data version; positive
     * @param MeshDrawPart geometryDrawPart Frozen expanded vertex range
     * @throws IllegalArgumentException When an identity, index or handle kind is invalid
     */
    public RenderObjectSnapshot(long objectIdentifier, ResourceHandle geometryHandle,
                                ResourceHandle materialHandle,
                                MatrixFourByFour objectToWorld,
                                MatrixFourByFour previousObjectToWorld,
                                AxisAlignedBounds worldBounds, long visibilityMask,
                                boolean castsShadow, boolean isTransparent,
                                int geometryPartIndex, int materialSlotIndex,
                                MaterialInstance materialInstance,
                                MaterialObjectOverrides materialOverrides,
                                long objectDataVersion, MeshDrawPart geometryDrawPart) {
        if (objectIdentifier <= 0L || objectDataVersion <= 0L) {
            throw new IllegalArgumentException(
                    "Object identity and data version must be positive");
        }
        if (geometryPartIndex < 0 || materialSlotIndex < 0) {
            throw new IllegalArgumentException("Part and material slot indices must not be negative");
        }
        if (Objects.requireNonNull(geometryHandle, "geometryHandle").getResourceKind()
                != ResourceKind.MESH) {
            throw new IllegalArgumentException("Geometry handles address MESH resources");
        }
        if (Objects.requireNonNull(materialHandle, "materialHandle").getResourceKind()
                != ResourceKind.MATERIAL) {
            throw new IllegalArgumentException("Material handles address MATERIAL resources");
        }
        m_object_identifier = objectIdentifier;
        m_geometry_handle = geometryHandle;
        m_material_handle = materialHandle;
        m_object_to_world = Objects.requireNonNull(objectToWorld, "objectToWorld");
        m_previous_object_to_world = Objects.requireNonNull(previousObjectToWorld,
                "previousObjectToWorld");
        m_world_bounds = Objects.requireNonNull(worldBounds, "worldBounds");
        m_visibility_mask = visibilityMask;
        m_casts_shadow = castsShadow;
        m_is_transparent = isTransparent;
        m_geometry_part_index = geometryPartIndex;
        m_material_slot_index = materialSlotIndex;
        m_material_instance = materialInstance;
        m_material_overrides = materialOverrides;
        m_object_data_version = objectDataVersion;
        m_geometry_draw_part = Objects.requireNonNull(geometryDrawPart, "geometryDrawPart");
    }

    /**
     * @return long Stable object identity
     */
    public long getObjectIdentifier() {
        return m_object_identifier;
    }

    /**
     * @return ResourceHandle MESH handle
     */
    public ResourceHandle getGeometryHandle() {
        return m_geometry_handle;
    }

    /**
     * @return ResourceHandle MATERIAL handle
     */
    public ResourceHandle getMaterialHandle() {
        return m_material_handle;
    }

    /**
     * @return MatrixFourByFour Current transform
     */
    public MatrixFourByFour getObjectToWorld() {
        return m_object_to_world;
    }

    /**
     * @return MatrixFourByFour Previous transform
     */
    public MatrixFourByFour getPreviousObjectToWorld() {
        return m_previous_object_to_world;
    }

    /**
     * @return AxisAlignedBounds World bounds
     */
    public AxisAlignedBounds getWorldBounds() {
        return m_world_bounds;
    }

    /**
     * @return long Layer mask
     */
    public long getVisibilityMask() {
        return m_visibility_mask;
    }

    /**
     * @return boolean Whether the object casts shadows
     */
    public boolean castsShadow() {
        return m_casts_shadow;
    }

    /**
     * @return boolean Whether the object is transparent
     */
    public boolean isTransparent() {
        return m_is_transparent;
    }

    /**
     * @return int Geometry part index
     */
    public int getGeometryPartIndex() {
        return m_geometry_part_index;
    }

    /**
     * @return int Material slot index
     */
    public int getMaterialSlotIndex() {
        return m_material_slot_index;
    }

    /**
     * @return MaterialInstance Instance overrides, or null
     */
    public MaterialInstance getMaterialInstance() {
        return m_material_instance;
    }

    /**
     * @return MaterialObjectOverrides Object overrides, or null
     */
    public MaterialObjectOverrides getMaterialOverrides() {
        return m_material_overrides;
    }

    /**
     * @return long Object data version
     */
    public long getObjectDataVersion() {
        return m_object_data_version;
    }

    /**
     * @return MeshDrawPart Frozen expanded vertex range
     */
    public MeshDrawPart getGeometryDrawPart() {
        return m_geometry_draw_part;
    }
}
