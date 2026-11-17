package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Arrays are privately copied and elements are immutable; closing is owned by
 * the frame coordinator, and readers must not race a close.
 * Stable objects, lights and the view of one execution. It owns the asset snapshot lease it was
 * built with and closes only that lease.
 */
public final class SceneSnapshot implements AutoCloseable {
    private final ExecutionIdentity m_execution_identity;
    private final long m_scene_revision;
    private final AssetSnapshot m_asset_snapshot;
    private final RenderObjectSnapshot[] m_render_objects;
    private final LightSnapshot[] m_lights;
    private final ViewSnapshot m_view_snapshot;
    private boolean m_is_closed;

    /**
     * @param ExecutionIdentity executionIdentity Execution this scene belongs to
     * @param long sceneRevision Scene revision; positive
     * @param AssetSnapshot assetSnapshot Snapshot covering every referenced asset and dependency
     * @param RenderObjectSnapshot[] renderObjects Frozen objects with unique identities
     * @param LightSnapshot[] lights Frozen lights with unique identities
     * @param ViewSnapshot viewSnapshot View of this scene
     * @throws IllegalArgumentException When the revision is not positive or identities repeat
     */
    public SceneSnapshot(ExecutionIdentity executionIdentity, long sceneRevision,
                         AssetSnapshot assetSnapshot, RenderObjectSnapshot[] renderObjects,
                         LightSnapshot[] lights, ViewSnapshot viewSnapshot) {
        if (sceneRevision <= 0L) {
            throw new IllegalArgumentException(
                    "sceneRevision must be positive: " + sceneRevision);
        }
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        m_scene_revision = sceneRevision;
        m_asset_snapshot = Objects.requireNonNull(assetSnapshot, "assetSnapshot");
        m_render_objects = Objects.requireNonNull(renderObjects, "renderObjects").clone();
        m_lights = Objects.requireNonNull(lights, "lights").clone();
        m_view_snapshot = Objects.requireNonNull(viewSnapshot, "viewSnapshot");
        Set<Long> objectIdentifiers = new HashSet<>();
        for (RenderObjectSnapshot renderObject : m_render_objects) {
            Objects.requireNonNull(renderObject, "renderObject");
            if (!objectIdentifiers.add(renderObject.getObjectIdentifier())) {
                throw new IllegalArgumentException(
                        "Duplicate object identifier: " + renderObject.getObjectIdentifier());
            }
        }
        Set<Long> lightIdentifiers = new HashSet<>();
        for (LightSnapshot light : m_lights) {
            Objects.requireNonNull(light, "light");
            if (!lightIdentifiers.add(light.getLightIdentifier())) {
                throw new IllegalArgumentException(
                        "Duplicate light identifier: " + light.getLightIdentifier());
            }
        }
    }

    /**
     * @return ExecutionIdentity Execution this scene belongs to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @return long Scene revision
     */
    public long getSceneRevision() {
        return m_scene_revision;
    }

    /**
     * @return ViewSnapshot View of this scene
     */
    public ViewSnapshot getViewSnapshot() {
        return m_view_snapshot;
    }

    /**
     * @return AssetSnapshot Borrowed asset snapshot
     */
    public AssetSnapshot getAssetSnapshot() {
        return m_asset_snapshot;
    }

    /**
     * @return int Number of frozen objects
     */
    public int getObjectCount() {
        return m_render_objects.length;
    }

    /**
     * @return int Number of frozen lights
     */
    public int getLightCount() {
        return m_lights.length;
    }

    /**
     * @param int objectIndex Zero-based object index
     * @return RenderObjectSnapshot Frozen object at that index
     * @throws IllegalArgumentException When the index is out of range
     */
    public RenderObjectSnapshot getObject(int objectIndex) {
        if (objectIndex < 0 || objectIndex >= m_render_objects.length) {
            throw new IllegalArgumentException("Object index out of range: " + objectIndex);
        }
        return m_render_objects[objectIndex];
    }

    /**
     * @param int lightIndex Zero-based light index
     * @return LightSnapshot Frozen light at that index
     * @throws IllegalArgumentException When the index is out of range
     */
    public LightSnapshot getLight(int lightIndex) {
        if (lightIndex < 0 || lightIndex >= m_lights.length) {
            throw new IllegalArgumentException("Light index out of range: " + lightIndex);
        }
        return m_lights[lightIndex];
    }

    /**
     * @return boolean Whether this snapshot refuses further reads
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Closes only the asset snapshot lease this scene owns.
     */
    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_asset_snapshot.close();
    }
}
