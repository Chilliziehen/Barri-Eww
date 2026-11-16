package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/** Unit tests for the coordination-side asset protocol. */
class AssetManagerTests {

    private static ImageResourceDescription createDescription() {
        return new ImageResourceDescription(ResourceOwnership.ASSET,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                4, 4, 1, 1, 1, 1, Set.of(ResourceUsage.SAMPLED));
    }

    private static AssetContent createTextureContent() {
        return new TextureAssetContent(createDescription(), List.of());
    }

    private static AssetManager createManager(ExecutorService executor) {
        AssetSource source = (assetIdentifier, cancellationToken) -> new byte[] {1, 2, 3};
        AssetDecoder decoder = (assetIdentifier, sourceBytes, cancellationToken) ->
                new DecodedAssetCandidate(assetIdentifier,
                        new TextureAssetContent(createDescription(), List.of()), 1L);
        return new AssetManager(Map.of(AssetType.TEXTURE, source),
                Map.of(AssetType.TEXTURE, decoder), executor, 8, 16, 1024, 4);
    }

    private static ExecutorService createDirectExecutor() {
        return new java.util.concurrent.AbstractExecutorService() {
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
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) {
                return true;
            }
        };
    }

    @Test
    void requestPendingThenPublishCompletesTheLoad() throws RenderingOperationException {
        AssetManager manager = createManager(createDirectExecutor());
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/stone");

        AssetLease pendingLease = manager.request(assetIdentifier, AssetType.TEXTURE);
        assertTrue(pendingLease.getVersion().isEmpty());
        assertEquals(1, manager.publishCompletedLoads(4));
        assertEquals(AssetLoadState.PUBLISHED, manager.getLoadState(assetIdentifier));

        try (AssetLease publishedLease = manager.request(assetIdentifier, AssetType.TEXTURE)) {
            assertTrue(publishedLease.getVersion().isPresent());
            assertEquals(1L, publishedLease.getVersion().orElseThrow().getReference()
                    .getContentVersion());
        }
        assertTrue(pendingLease.getVersion().isEmpty());
        pendingLease.close();
        manager.close();
        assertTrue(manager.isClosed());
        assertThrows(RenderingOperationException.class,
                () -> manager.request(assetIdentifier, AssetType.TEXTURE));
    }

    @Test
    void generatedContentPublishesNewVersionsAndRequiresPublishedDependencies()
            throws RenderingOperationException {
        AssetManager manager = createManager(createDirectExecutor());
        AssetIdentifier dependencyIdentifier = new AssetIdentifier("barrieww", "texture/base");
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/oak");
        manager.publishGeneratedAsset(dependencyIdentifier, createTextureContent());

        AssetContent dependentContent = new AssetContent() {
            @Override
            public AssetType getAssetType() {
                return AssetType.MATERIAL;
            }

            @Override
            public List<AssetIdentifier> getDependencies() {
                return List.of(dependencyIdentifier);
            }
        };
        AssetVersionReference firstReference = manager.publishGeneratedAsset(materialIdentifier,
                dependentContent);
        AssetVersionReference secondReference = manager.publishGeneratedAsset(materialIdentifier,
                dependentContent);
        assertEquals(1L, firstReference.getContentVersion());
        assertEquals(2L, secondReference.getContentVersion());

        AssetIdentifier missingIdentifier = new AssetIdentifier("barrieww", "material/unknown");
        AssetContent missingDependencyContent = new AssetContent() {
            @Override
            public AssetType getAssetType() {
                return AssetType.MATERIAL;
            }

            @Override
            public List<AssetIdentifier> getDependencies() {
                return List.of(missingIdentifier);
            }
        };
        RenderingOperationException missingFailure = assertThrows(
                RenderingOperationException.class,
                () -> manager.publishGeneratedAsset(new AssetIdentifier("barrieww", "material/x"),
                        missingDependencyContent));
        assertEquals(RenderingErrorCode.UNINITIALIZED_READ,
                missingFailure.getFailure().getErrorCode());
        manager.close();
    }

    @Test
    void snapshotIncludesDependencyClosureAndReleasesLeases() throws RenderingOperationException {
        AssetManager manager = createManager(createDirectExecutor());
        AssetIdentifier textureIdentifier = new AssetIdentifier("barrieww", "texture/base");
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/oak");
        manager.publishGeneratedAsset(textureIdentifier, createTextureContent());
        manager.publishGeneratedAsset(materialIdentifier, new AssetContent() {
            @Override
            public AssetType getAssetType() {
                return AssetType.MATERIAL;
            }

            @Override
            public List<AssetIdentifier> getDependencies() {
                return List.of(textureIdentifier);
            }
        });

        AssetSnapshot snapshot = manager.snapshot(List.of(materialIdentifier));
        assertEquals(2, snapshot.getVersions().size());
        assertTrue(snapshot.containsAll(List.of(materialIdentifier, textureIdentifier)));
        assertEquals(textureIdentifier,
                snapshot.getVersion(textureIdentifier).getReference().getAssetIdentifier());
        assertThrows(IllegalArgumentException.class, () -> snapshot.getVersion(
                new AssetIdentifier("barrieww", "texture/missing")));
        snapshot.close();
        snapshot.close();
        assertTrue(snapshot.isClosed());
        assertEquals(AssetLoadState.RELEASE_REQUESTED,
                manager.getLoadState(materialIdentifier));

        assertThrows(RenderingOperationException.class, () -> manager.snapshot(
                List.of(new AssetIdentifier("barrieww", "texture/missing"))));
        manager.close();
    }

    @Test
    void typeMismatchAndCapacityAreRejected() throws RenderingOperationException {
        AssetManager manager = createManager(createDirectExecutor());
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/stone");
        manager.publishGeneratedAsset(assetIdentifier, createTextureContent());

        RenderingOperationException typeFailure = assertThrows(RenderingOperationException.class,
                () -> manager.request(assetIdentifier, AssetType.MATERIAL));
        assertEquals(RenderingErrorCode.TYPE_MISMATCH, typeFailure.getFailure().getErrorCode());

        AssetManager smallManager = new AssetManager(Map.of(), Map.of(),
                createDirectExecutor(), 1, 1, 16, 1);
        smallManager.publishGeneratedAsset(new AssetIdentifier("barrieww", "a"),
                createTextureContent());
        RenderingOperationException capacityFailure = assertThrows(
                RenderingOperationException.class,
                () -> smallManager.publishGeneratedAsset(new AssetIdentifier("barrieww", "b"),
                        createTextureContent()));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                capacityFailure.getFailure().getErrorCode());
        manager.close();
        smallManager.close();
    }

    @Test
    void managerRejectsForeignThreadsAndInvalidConstruction() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssetManager(Map.of(AssetType.MESH,
                        (assetIdentifier, cancellationToken) -> new byte[] {1}),
                        Map.of(), createDirectExecutor(), 1, 1, 16, 1));
        AssetManager manager = createManager(createDirectExecutor());
        Throwable[] capturedFailure = new Throwable[1];
        Thread otherThread = new Thread(() -> {
            try {
                manager.request(new AssetIdentifier("barrieww", "texture/threaded"),
                        AssetType.TEXTURE);
            } catch (Throwable failure) {
                capturedFailure[0] = failure;
            }
        });
        otherThread.start();
        try {
            otherThread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        assertTrue(capturedFailure[0] instanceof IllegalStateException);
        manager.close();
    }
}
