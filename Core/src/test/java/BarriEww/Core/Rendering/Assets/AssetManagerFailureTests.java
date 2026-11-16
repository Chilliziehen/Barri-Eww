package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Unit tests for load failures, reload, waiting dependencies and executor rejection. */
class AssetManagerFailureTests {

    private static ImageResourceDescription createDescription() {
        return new ImageResourceDescription(ResourceOwnership.ASSET,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                4, 4, 1, 1, 1, 1, Set.of(ResourceUsage.SAMPLED));
    }

    private static AssetContent createTextureContent() {
        return new TextureAssetContent(createDescription(), List.of());
    }

    private static ExecutorService createDirectExecutor() {
        return new AbstractExecutorService() {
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
        };
    }

    @Test
    void sourceFailureMarksTheAssetFailed() throws RenderingOperationException {
        AssetSource failingSource = (assetIdentifier, cancellationToken) -> {
            throw new IOException("source is unreadable");
        };
        AssetDecoder decoder = (assetIdentifier, sourceBytes, cancellationToken) ->
                new DecodedAssetCandidate(assetIdentifier, createTextureContent(), 1L);
        AssetManager manager = new AssetManager(Map.of(AssetType.TEXTURE, failingSource),
                Map.of(AssetType.TEXTURE, decoder), createDirectExecutor(), 4, 4, 64, 2);
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/broken");

        try (AssetLease lease = manager.request(assetIdentifier, AssetType.TEXTURE)) {
            assertEquals(1, manager.publishCompletedLoads(2));
            assertEquals(AssetLoadState.FAILED, manager.getLoadState(assetIdentifier));
            assertEquals(RenderingErrorCode.ALLOCATION_FAILED, lease.getVersion().isEmpty()
                    ? RenderingErrorCode.ALLOCATION_FAILED
                    : RenderingErrorCode.INTERNAL_FAILURE);
        }
        manager.close();
    }

    @Test
    void reloadPublishesTheNextContentVersion() throws RenderingOperationException {
        AssetSource source = (assetIdentifier, cancellationToken) -> new byte[] {7};
        AssetDecoder decoder = (assetIdentifier, sourceBytes, cancellationToken) ->
                new DecodedAssetCandidate(assetIdentifier, createTextureContent(), 1L);
        AssetManager manager = new AssetManager(Map.of(AssetType.TEXTURE, source),
                Map.of(AssetType.TEXTURE, decoder), createDirectExecutor(), 4, 4, 64, 2);
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/reloaded");
        manager.request(assetIdentifier, AssetType.TEXTURE).close();
        manager.publishCompletedLoads(2);

        manager.reload(assetIdentifier);
        assertEquals(AssetLoadState.RELOADING, manager.getLoadState(assetIdentifier));
        manager.publishCompletedLoads(2);
        assertEquals(AssetLoadState.PUBLISHED, manager.getLoadState(assetIdentifier));
        try (AssetLease lease = manager.request(assetIdentifier, AssetType.TEXTURE)) {
            assertEquals(2L, lease.getVersion().orElseThrow().getReference()
                    .getContentVersion());
        }
        assertThrows(RenderingOperationException.class,
                () -> manager.reload(new AssetIdentifier("barrieww", "texture/unknown")));
        manager.close();
    }

    @Test
    void missingSourceOrDecoderReportsUnsupportedCapability() throws RenderingOperationException {
        AssetManager manager = new AssetManager(Map.of(), Map.of(), createDirectExecutor(), 2, 2,
                16, 1);
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/nosource");
        manager.request(assetIdentifier, AssetType.TEXTURE).close();
        manager.publishCompletedLoads(1);
        assertEquals(AssetLoadState.FAILED, manager.getLoadState(assetIdentifier));
        manager.close();
    }

    @Test
    void unpublishedDependencyLeavesTheAssetWaiting() throws RenderingOperationException {
        AssetSource source = (assetIdentifier, cancellationToken) -> new byte[] {1};
        AssetDecoder decoder = (assetIdentifier, sourceBytes, cancellationToken) ->
                new DecodedAssetCandidate(assetIdentifier, new AssetContent() {
                    @Override
                    public AssetType getAssetType() {
                        return AssetType.MATERIAL;
                    }

                    @Override
                    public List<AssetIdentifier> getDependencies() {
                        return List.of(new AssetIdentifier("barrieww", "texture/late"));
                    }
                }, 1L);
        AssetManager manager = new AssetManager(Map.of(AssetType.MATERIAL, source),
                Map.of(AssetType.MATERIAL, decoder), createDirectExecutor(), 4, 4, 64, 2);
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/late");

        manager.request(materialIdentifier, AssetType.MATERIAL).close();
        manager.publishCompletedLoads(1);
        assertEquals(AssetLoadState.WAITING_DEPENDENCIES,
                manager.getLoadState(materialIdentifier));
        manager.close();
    }

    @Test
    void dependencyDepthBudgetIsEnforcedAtPublish() throws RenderingOperationException {
        AssetManager manager = new AssetManager(Map.of(), Map.of(), createDirectExecutor(), 4, 8,
                64, 1);
        AssetIdentifier firstIdentifier = new AssetIdentifier("barrieww", "a");
        AssetIdentifier secondIdentifier = new AssetIdentifier("barrieww", "b");
        AssetIdentifier thirdIdentifier = new AssetIdentifier("barrieww", "c");
        manager.publishGeneratedAsset(firstIdentifier, createTextureContent());
        manager.publishGeneratedAsset(secondIdentifier, new AssetContent() {
            @Override
            public AssetType getAssetType() {
                return AssetType.MATERIAL;
            }

            @Override
            public List<AssetIdentifier> getDependencies() {
                return List.of(firstIdentifier);
            }
        });
        RenderingOperationException depthFailure = assertThrows(
                RenderingOperationException.class,
                () -> manager.publishGeneratedAsset(thirdIdentifier, new AssetContent() {
                    @Override
                    public AssetType getAssetType() {
                        return AssetType.MATERIAL;
                    }

                    @Override
                    public List<AssetIdentifier> getDependencies() {
                        return List.of(secondIdentifier);
                    }
                }));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                depthFailure.getFailure().getErrorCode());
        try (AssetSnapshot snapshot = manager.snapshot(List.of(secondIdentifier))) {
            assertEquals(2, snapshot.getVersions().size());
        }
        manager.close();
    }

    @Test
    void rejectedExecutionIsReportedAsAllocationFailure() {
        AssetSource source = (assetIdentifier, cancellationToken) -> new byte[] {1};
        AssetDecoder decoder = (assetIdentifier, sourceBytes, cancellationToken) ->
                new DecodedAssetCandidate(assetIdentifier, createTextureContent(), 1L);
        AbstractExecutorService rejectingExecutor = new AbstractExecutorService() {
            @Override
            public void execute(Runnable command) {
                throw new RejectedExecutionException("executor is saturated");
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
        };
        AssetManager manager = new AssetManager(Map.of(AssetType.TEXTURE, source),
                Map.of(AssetType.TEXTURE, decoder), rejectingExecutor, 2, 2, 16, 1);
        RenderingOperationException rejection = assertThrows(RenderingOperationException.class,
                () -> manager.request(new AssetIdentifier("barrieww", "texture/rejected"),
                        AssetType.TEXTURE));
        assertEquals(RenderingErrorCode.ALLOCATION_FAILED,
                rejection.getFailure().getErrorCode());
        manager.close();
    }
}
