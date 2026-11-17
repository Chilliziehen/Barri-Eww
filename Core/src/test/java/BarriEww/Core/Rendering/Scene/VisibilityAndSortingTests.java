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
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Materials.MeshDrawPart;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Unit tests for candidate collection, refinement and draw packet ordering. */
class VisibilityAndSortingTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(81L, 1L, 1L, 0L);

    private static AssetSnapshot createAssetSnapshot(AssetManager[] managerHolder)
            throws Exception {
        AssetManager manager = new AssetManager(Map.of(), Map.of(), new AbstractExecutorService() {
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
        return new ViewSnapshot(1L, 1L, 64, 64, MatrixFourByFour.createIdentity(),
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(), 0.0f, 0.0f,
                0.0f, 0.0f, false, null);
    }

    private static RenderObjectSnapshot createObject(long objectIdentifier, long visibilityMask,
                                                     boolean castsShadow,
                                                     AxisAlignedBounds bounds) {
        return new RenderObjectSnapshot(objectIdentifier,
                new ResourceHandle(81L, 0, 1L, ResourceKind.MESH),
                new ResourceHandle(81L, 1, 1L, ResourceKind.MATERIAL),
                MatrixFourByFour.createIdentity(), MatrixFourByFour.createIdentity(), bounds,
                visibilityMask, castsShadow, false, 0, 0, null, null, 1L,
                new MeshDrawPart(0L, 3L, 0));
    }

    private static DrawPacket createPacket(long objectIdentifier, long pipelineKey,
                                            float viewDepth, long stableKey) {
        return new DrawPacket(objectIdentifier, 0,
                new ResourceHandle(81L, 0, 1L, ResourceKind.MESH), 1L, pipelineKey, 0L, 0L, 3L, 1,
                viewDepth, stableKey);
    }

    @Test
    void candidatesFilterByMaskShadowFlagAndView() throws Exception {
        AssetManager[] managerHolder = new AssetManager[1];
        AssetSnapshot assetSnapshot = createAssetSnapshot(managerHolder);
        AxisAlignedBounds visibleBounds = new AxisAlignedBounds(-0.5f, -0.5f, 0.5f, 0.5f, 0.5f,
                0.5f);
        AxisAlignedBounds farBounds = new AxisAlignedBounds(100.0f, 100.0f, 100.0f, 101.0f,
                101.0f, 101.0f);
        SceneSnapshot sceneSnapshot = new SceneSnapshot(m_execution_identity, 1L, assetSnapshot,
                new RenderObjectSnapshot[] {
                    createObject(1L, 1L, true, visibleBounds),
                    createObject(2L, 2L, true, visibleBounds),
                    createObject(3L, 1L, false, visibleBounds),
                    createObject(4L, 1L, true, farBounds)},
                new LightSnapshot[0], createView());
        VisibilitySelector selector = new VisibilitySelector(
                RenderingLimits.createDevelopmentDefaults());

        assertEquals(List.of(0, 1, 2), toList(selector.collectCandidates(sceneSnapshot, 0L, false)));
        assertEquals(List.of(0, 2), toList(selector.collectCandidates(sceneSnapshot, 1L, false)));
        assertEquals(List.of(0), toList(selector.collectCandidates(sceneSnapshot, 1L, true)));

        int[] destinationIndices = new int[3];
        assertEquals(2, selector.refineVisibleObjects(sceneSnapshot,
                new int[] {0, 1, 3}, sceneSnapshot.getViewSnapshot(), destinationIndices));
        assertEquals(0, destinationIndices[0]);
        assertEquals(1, destinationIndices[1]);
        assertThrows(IllegalArgumentException.class, () -> selector.refineVisibleObjects(
                sceneSnapshot, new int[] {0, 1}, sceneSnapshot.getViewSnapshot(), new int[1]));
        assertThrows(IllegalArgumentException.class, () -> selector.refineVisibleObjects(
                sceneSnapshot, new int[] {9}, sceneSnapshot.getViewSnapshot(), new int[1]));

        sceneSnapshot.close();
        managerHolder[0].close();
    }

    @Test
    void frustumTestRejectsBoundsBehindTheCamera() {
        VisibilitySelector selector = new VisibilitySelector(
                RenderingLimits.createDevelopmentDefaults());
        AxisAlignedBounds behindBounds = new AxisAlignedBounds(-1.0f, -1.0f, 2.0f, 1.0f, 1.0f,
                3.0f);

        assertFalse(selector.intersectsView(behindBounds, createView()));
        assertTrue(selector.intersectsView(new AxisAlignedBounds(-0.5f, -0.5f, 0.5f, 0.5f, 0.5f,
                0.5f), createView()));
    }

    @Test
    void packetValidatesDomainAndOrdersOpaqueByPipelineThenSelection() {
        DrawPacket firstPacket = createPacket(1L, 5L, 0.5f, 1L);
        DrawPacket secondPacket = createPacket(2L, 3L, 0.5f, 2L);
        DrawPacket[] packets = {firstPacket, secondPacket};

        new DrawPacketSorter().sortOpaque(packets, 2);
        assertEquals(2L, packets[0].getObjectIdentifier());
        assertEquals(1L, packets[1].getObjectIdentifier());

        assertThrows(IllegalArgumentException.class, () -> createPacket(0L, 1L, 0.0f, 1L));
        assertThrows(IllegalArgumentException.class, () -> new DrawPacket(1L, -1,
                new ResourceHandle(81L, 0, 1L, ResourceKind.MESH), 1L, 0L, 0L, 0L, 1L, 0, 0.0f,
                0L));
        assertThrows(IllegalArgumentException.class, () -> new DrawPacket(1L, 0,
                new ResourceHandle(81L, 0, 1L, ResourceKind.MESH), 1L, 0L, 0L, 0L, 1L, 0,
                Float.NaN, 0L));
        assertThrows(IllegalArgumentException.class, () -> new DrawPacketSorter().sortOpaque(
                packets, 3));
    }

    @Test
    void transparentPacketsSortBackToFrontWithStableTies() {
        DrawPacket nearPacket = createPacket(1L, 9L, 1.0f, 1L);
        DrawPacket farPacket = createPacket(2L, 1L, 8.0f, 2L);
        DrawPacket[] packets = {nearPacket, farPacket};

        new DrawPacketSorter().sortTransparent(packets, 2);
        assertEquals(2L, packets[0].getObjectIdentifier());
        assertEquals(1L, packets[1].getObjectIdentifier());
        assertThrows(IllegalArgumentException.class,
                () -> new DrawPacketSorter().sortTransparent(packets, -1));
    }

    private static List<Integer> toList(int[] values) {
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
        for (int value : values) {
            list.add(value);
        }
        return list;
    }
}
