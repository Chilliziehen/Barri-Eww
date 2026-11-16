package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for decoded asset content and version values. */
class AssetContentTests {

    private static ImageResourceDescription createDescription() {
        return new ImageResourceDescription(ResourceOwnership.ASSET,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                4, 4, 1, 1, 1, 1, Set.of(ResourceUsage.SAMPLED));
    }

    private static TextureUploadContent createUpload(ResourceRange range) {
        return new TextureUploadContent(range, new byte[] {1, 2, 3, 4},
                16L, 64L);
    }

    @Test
    void textureUploadCopiesBytesAndValidatesPitches() {
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);
        byte[] bytes = {1, 2, 3, 4};
        TextureUploadContent upload = new TextureUploadContent(range, bytes, 16L, 64L);
        bytes[0] = 9;
        byte[] returnedBytes = upload.getBytes();
        returnedBytes[1] = 9;

        assertArrayEquals(new byte[] {1, 2, 3, 4}, upload.getBytes());
        assertEquals(range, upload.getRange());
        assertEquals(16L, upload.getRowPitchBytes());
        assertEquals(64L, upload.getImagePitchBytes());
        assertTrue(upload.toString().contains("rowPitch=16"));
        assertThrows(IllegalArgumentException.class,
                () -> new TextureUploadContent(range, new byte[0], 0L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new TextureUploadContent(range, new byte[] {1}, -1L, 0L));
        assertEquals(upload, new TextureUploadContent(range, new byte[] {1, 2, 3, 4}, 16L, 64L));
        assertEquals(upload.hashCode(), new TextureUploadContent(range,
                new byte[] {1, 2, 3, 4}, 16L, 64L).hashCode());
        assertNotEquals(upload, new TextureUploadContent(range, new byte[] {1, 2, 3, 5}, 16L,
                64L));
    }

    @Test
    void textureContentValidatesUploadRangesAndReportsTextureKind() {
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);
        TextureAssetContent content = new TextureAssetContent(createDescription(),
                List.of(createUpload(range)));

        assertEquals(AssetType.TEXTURE, content.getAssetType());
        assertTrue(content.getDependencies().isEmpty());
        assertEquals(1, content.getInitialUploads().size());
        assertEquals(createDescription(), content.getDescription());
        assertThrows(IllegalArgumentException.class, () -> new TextureAssetContent(
                createDescription(), List.of(createUpload(
                        ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 4, 0,
                                1)))));
    }

    @Test
    void meshPartChecksRangeOverflow() {
        MeshPart meshPart = new MeshPart(6L, 12L, 1);
        assertEquals(6L, meshPart.getFirstIndex());
        assertEquals(12L, meshPart.getIndexCount());
        assertEquals(1, meshPart.getMaterialSlotIndex());
        assertEquals(meshPart, new MeshPart(6L, 12L, 1));
        assertEquals(meshPart.hashCode(), new MeshPart(6L, 12L, 1).hashCode());
        assertTrue(meshPart.toString().contains("first=6"));
        assertThrows(IllegalArgumentException.class, () -> new MeshPart(-1L, 1L, 0));
        assertThrows(IllegalArgumentException.class, () -> new MeshPart(0L, -1L, 0));
        assertThrows(IllegalArgumentException.class, () -> new MeshPart(0L, 1L, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new MeshPart(Long.MAX_VALUE, 2L, 0));
    }

    @Test
    void assetVersionRejectsSelfDependencyAndDuplicates() {
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "mesh/stone");
        AssetVersionReference versionReference = new AssetVersionReference(assetIdentifier, 1L);
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);
        AssetContent content = new TextureAssetContent(createDescription(),
                List.of(createUpload(range)));

        AssetVersion assetVersion = new AssetVersion(versionReference, content, List.of());
        assertEquals(versionReference, assetVersion.getReference());
        assertEquals(content, assetVersion.getContent());
        assertTrue(assetVersion.getDependencies().isEmpty());

        AssetIdentifier dependencyIdentifier = new AssetIdentifier("barrieww", "textrm/shader");
        AssetVersionReference dependencyReference =
                new AssetVersionReference(dependencyIdentifier, 2L);
        AssetVersion versionWithDependency = new AssetVersion(versionReference, content,
                List.of(dependencyReference));
        assertEquals(1, versionWithDependency.getDependencies().size());

        assertThrows(IllegalArgumentException.class,
                () -> new AssetVersion(versionReference, content, List.of(versionReference)));
        assertThrows(IllegalArgumentException.class, () -> new AssetVersion(versionReference,
                content, List.of(dependencyReference, dependencyReference)));
    }
}
