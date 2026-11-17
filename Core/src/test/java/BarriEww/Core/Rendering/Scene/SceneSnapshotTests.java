package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Assets.ShaderAssetContent;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Materials.MeshDrawPart;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Unit tests for view, light, object and scene snapshots. */
class SceneSnapshotTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(71L, 1L, 1L, 0L);

    private static AssetSnapshot createAssetSnapshot(AssetManager[] managerHolder)
            throws Exception {
        AssetManager manager = new AssetManager(Map.of(), Map.of(),
                new AbstractExecutorService() {
                    @Override
                    public void execute(Runnable command) {
                        command.run();
                    }

                    @Override
                    public void shutdown() {
                    }

                    @Override
                    public List<Runnable> shutdownNow() {
                        return List.of();
                    }

                    @Override
                    public boolean isShutdown() {
                        return false;
                    }

                    @Override
                    public boolean isTerminated() {
                        return false;
                    }

                    @Override
                    public boolean awaitTermination(long timeout, TimeUnit unit) {
                        return true;
                    }
                }, 4, 8, 64, 4);
        AssetIdentifier shaderIdentifier = new AssetIdentifier("barrieww", "shader/test");
        manager.publishGeneratedAsset(shaderIdentifier, new ShaderAssetContent(List.of(),
                List.of()));
        managerHolder[0] = manager;
        return manager.snapshot(List.of(shaderIdentifier));
    }

    private static ViewSnapshot createView() {
        return new ViewSnapshot(1L, 2L, 1920, 1080, MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(), 0.5f, -0.5f,
                0.0f, 0.0f, true, null);
    }

    private static RenderObjectSnapshot createObject(long objectIdentifier) {
        return new RenderObjectSnapshot(objectIdentifier,
                new ResourceHandle(71L, 0, 1L, ResourceKind.MESH),
                new ResourceHandle(71L, 1, 1L, ResourceKind.MATERIAL),
                MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(),
                new AxisAlignedBounds(-1.0f, -1.0f, -1.0f, 1.0f, 1.0f, 1.0f), 1L, true, false, 0,
                0, null, null, 1L, new MeshDrawPart(0L, 6L, 0));
    }

    private static LightSnapshot createPointLight(long lightIdentifier) {
        return new LightSnapshot(lightIdentifier, LightKind.POINT, 0.0f, 0.0f, 0.0f, 0.0f, -1.0f,
                0.0f, 1.0f, 1.0f, 1.0f, 2.0f, 10.0f, 0.0f, 0.0f, true, 3, 1L);
    }

    @Test
    void viewSnapshotPrecomputesWorldToClip() {
        ViewSnapshot viewSnapshot = createView();

        assertEquals(1L, viewSnapshot.getViewIdentifier());
        assertEquals(2L, viewSnapshot.getCameraGeneration());
        assertEquals(1920, viewSnapshot.getWidth());
        assertEquals(1080, viewSnapshot.getHeight());
        assertTrue(viewSnapshot.isCameraCut());
        assertEquals(0.5f, viewSnapshot.getJitterX(), 0.0f);
        assertEquals(-0.5f, viewSnapshot.getJitterY(), 0.0f);
        assertEquals(0.0f, viewSnapshot.getPreviousJitterX(), 0.0f);
        assertEquals(MatrixFourByFour.createIdentity().getValues()[0],
                viewSnapshot.getWorldToClip().getValues()[0], 0.0f);
        assertThrows(IllegalArgumentException.class, () -> new ViewSnapshot(0L, 1L, 8, 8,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false, null));
        assertThrows(IllegalArgumentException.class, () -> new ViewSnapshot(1L, 1L, 0, 8,
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), 0.0f, 0.0f, 0.0f, 0.0f, false, null));
    }

    @Test
    void lightSnapshotNormalizesDirectionAndChecksDomain() {
        LightSnapshot light = createPointLight(5L);

        assertEquals(5L, light.getLightIdentifier());
        assertEquals(LightKind.POINT, light.getLightKind());
        assertEquals(-1.0f, light.getDirectionY(), 0.0f);
        assertEquals(10.0f, light.getRange(), 0.0f);
        assertTrue(light.castsShadow());
        assertEquals(3, light.getShadowPriority());
        assertTrue(light.affects(new AxisAlignedBounds(-1.0f, -1.0f, -1.0f, 1.0f, 1.0f, 1.0f)));
        assertFalse(light.affects(new AxisAlignedBounds(100.0f, 100.0f, 100.0f, 101.0f, 101.0f,
                101.0f)));
        assertThrows(IllegalArgumentException.class, () -> new LightSnapshot(5L, LightKind.POINT,
                0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f, 10.0f, 0.0f, 0.0f,
                true, 0, 1L));
        assertThrows(IllegalArgumentException.class, () -> new LightSnapshot(5L, LightKind.POINT,
                0.0f, 0.0f, 0.0f, 0.0f, -1.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f,
                true, 0, 1L));
        assertThrows(IllegalArgumentException.class, () -> new LightSnapshot(5L, LightKind.SPOT,
                0.0f, 0.0f, 0.0f, 0.0f, -1.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f, 10.0f, 0.1f, 0.9f,
                true, 0, 1L));
    }

    @Test
    void renderObjectValidatesHandleKindsAndIndices() {
        RenderObjectSnapshot renderObject = createObject(9L);

        assertEquals(9L, renderObject.getObjectIdentifier());
        assertEquals(ResourceKind.MESH, renderObject.getGeometryHandle().getResourceKind());
        assertEquals(ResourceKind.MATERIAL, renderObject.getMaterialHandle().getResourceKind());
        assertTrue(renderObject.castsShadow());
        assertFalse(renderObject.isTransparent());
        assertEquals(6L, renderObject.getGeometryDrawPart().getVertexCount());
        assertThrows(IllegalArgumentException.class, () -> new RenderObjectSnapshot(0L,
                new ResourceHandle(71L, 0, 1L, ResourceKind.MESH),
                new ResourceHandle(71L, 1, 1L, ResourceKind.MATERIAL),
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                new AxisAlignedBounds(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f), 1L, true, false, 0, 0,
                null, null, 1L, new MeshDrawPart(0L, 3L, 0)));
        assertThrows(IllegalArgumentException.class, () -> new RenderObjectSnapshot(1L,
                new ResourceHandle(71L, 0, 1L, ResourceKind.MATERIAL),
                new ResourceHandle(71L, 1, 1L, ResourceKind.MATERIAL),
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(),
                new AxisAlignedBounds(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f), 1L, true, false, 0, 0,
                null, null, 1L, new MeshDrawPart(0L, 3L, 0)));
    }

    @Test
    void sceneSnapshotCopiesArraysAndOwnsOnlyItsAssetLease() throws Exception {
        AssetManager[] managerHolder = new AssetManager[1];
        AssetSnapshot assetSnapshot = createAssetSnapshot(managerHolder);
        RenderObjectSnapshot[] objects = {createObject(1L)};
        LightSnapshot[] lights = {createPointLight(5L)};
        SceneSnapshot sceneSnapshot = new SceneSnapshot(m_execution_identity, 3L, assetSnapshot,
                objects, lights, createView());

        objects[0] = createObject(2L);
        assertEquals(1, sceneSnapshot.getObjectCount());
        assertEquals(1L, sceneSnapshot.getObject(0).getObjectIdentifier());
        assertEquals(1, sceneSnapshot.getLightCount());
        assertEquals(5L, sceneSnapshot.getLight(0).getLightIdentifier());
        assertEquals(3L, sceneSnapshot.getSceneRevision());
        assertEquals(assetSnapshot, sceneSnapshot.getAssetSnapshot());
        assertThrows(IllegalArgumentException.class, () -> sceneSnapshot.getObject(1));
        assertThrows(IllegalArgumentException.class, () -> sceneSnapshot.getLight(-1));

        sceneSnapshot.close();
        sceneSnapshot.close();
        assertTrue(sceneSnapshot.isClosed());
        managerHolder[0].close();

        assertThrows(IllegalArgumentException.class, () -> new SceneSnapshot(
                m_execution_identity, 0L, assetSnapshot, new RenderObjectSnapshot[0],
                new LightSnapshot[0], createView()));
    }

    @Test
    void sceneSnapshotRejectsDuplicateIdentities() throws Exception {
        AssetManager[] managerHolder = new AssetManager[1];
        AssetSnapshot assetSnapshot = createAssetSnapshot(managerHolder);

        assertThrows(IllegalArgumentException.class, () -> new SceneSnapshot(m_execution_identity,
                1L, assetSnapshot, new RenderObjectSnapshot[] {createObject(1L), createObject(1L)},
                new LightSnapshot[0], createView()));
        assertThrows(IllegalArgumentException.class, () -> new SceneSnapshot(m_execution_identity,
                1L, assetSnapshot, new RenderObjectSnapshot[0],
                new LightSnapshot[] {createPointLight(5L), createPointLight(5L)}, createView()));
        assetSnapshot.close();
        managerHolder[0].close();
    }
}
