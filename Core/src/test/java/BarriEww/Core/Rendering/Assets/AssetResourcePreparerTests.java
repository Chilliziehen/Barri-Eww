package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests of asset resource preparation: one handle per asset, uploads owned by one pass. */
class AssetResourcePreparerTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(901L, 1L, 1L, 0L);
    private static final long m_upload_pass_identifier = 5L;

    private static ImageResourceDescription textureDescription() {
        return new ImageResourceDescription(ResourceOwnership.ASSET,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM, 4, 4, 1,
                1, 1, 1, Set.of(ResourceUsage.SAMPLED, ResourceUsage.TRANSFER_DESTINATION));
    }

    private static AssetVersion textureVersion(String value, int fillByte) {
        ImageResourceDescription description = textureDescription();
        byte[] bytes = new byte[4 * 4 * 4];
        java.util.Arrays.fill(bytes, (byte) fillByte);
        TextureUploadContent uploadContent = new TextureUploadContent(
                ResourceRange.createImageRange(1, 0, 1, 0, 1), bytes, 4L * 4L, 4L * 4L * 4L);
        TextureAssetContent content = new TextureAssetContent(description,
                List.of(uploadContent));
        return new AssetVersion(
                new AssetVersionReference(new AssetIdentifier("test", value), 3L), content,
                List.of());
    }

    private static AssetVersion meshVersion(String value) {
        byte[] vertexBytes = new byte[64];
        byte[] indexBytes = new byte[12];
        MeshAssetContent content = new MeshAssetContent(vertexBytes, indexBytes, 16,
                List.of(), List.of(),
                new BarriEww.Core.Rendering.Scene.AxisAlignedBounds(0.0f, 0.0f, 0.0f, 1.0f, 1.0f,
                        1.0f), 7L);
        return new AssetVersion(
                new AssetVersionReference(new AssetIdentifier("test", value), 1L), content,
                List.of());
    }

    @Test
    void texturesBecomeOneImageAndOneUploadPerAsset() throws Exception {
        AssetResourcePreparer preparer = new AssetResourcePreparer(m_upload_pass_identifier);
        LogicalResourceRegistry registry = new LogicalResourceRegistry(901L, 4);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            preparer.prepareVersions(List.of(textureVersion("albedo", 7)), transaction,
                    requestBuilder);
            transaction.commit();
        }

        List<PreparedAssetResources> preparedAssets = preparer.getPreparedAssets();
        assertEquals(1, preparedAssets.size());
        PreparedAssetResources prepared = preparedAssets.get(0);
        assertEquals("albedo",
                prepared.getAssetIdentifier().getValue());
        assertTrue(prepared.getPrimaryHandle().getSlotGeneration() > 0L);
        assertEquals(1, prepared.getUploads().size());
        assertEquals(ResourceUploadKind.BUFFER_IMAGE_COPY,
                prepared.getUploads().get(0).getUploadKind());
        assertEquals(m_upload_pass_identifier,
                prepared.getUploads().get(0).getDeclaredPassIdentifier());
        assertEquals(1, requestBuilder.getUploadsForPass(m_upload_pass_identifier).size());
        assertTrue(requestBuilder.getIssuedUploadIdentifiers().contains(
                prepared.getUploads().get(0).getUploadIdentifier()));
    }

    @Test
    void theSameAssetIsPreparedAndUploadedOnlyOnce() throws Exception {
        AssetResourcePreparer preparer = new AssetResourcePreparer(m_upload_pass_identifier);
        LogicalResourceRegistry registry = new LogicalResourceRegistry(901L, 4);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        AssetVersion sharedTexture = textureVersion("shared", 3);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            preparer.prepareVersions(List.of(sharedTexture, sharedTexture), transaction,
                    requestBuilder);
            transaction.commit();
        }

        assertEquals(1, preparer.getPreparedAssets().size());
        assertEquals(1, requestBuilder.getUploadsForPass(m_upload_pass_identifier).size());
    }

    @Test
    void meshesBecomeVertexAndIndexBuffersWithUploads() throws Exception {
        AssetResourcePreparer preparer = new AssetResourcePreparer(m_upload_pass_identifier);
        LogicalResourceRegistry registry = new LogicalResourceRegistry(901L, 4);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            preparer.prepareVersions(List.of(meshVersion("cube")), transaction, requestBuilder);
            transaction.commit();
        }

        PreparedAssetResources prepared = preparer.getPreparedAssets().get(0);
        assertEquals(2, prepared.getBuffers().size());
        assertEquals(2, requestBuilder.getUploadsForPass(m_upload_pass_identifier).size());
        assertSame(prepared.getPrimaryHandle(),
                prepared.getBuffers().get(0).getResourceHandle());
    }

    @Test
    void unsupportedContentIsRejectedWithItsAssetIdentity() {
        AssetResourcePreparer preparer = new AssetResourcePreparer(m_upload_pass_identifier);
        LogicalResourceRegistry registry = new LogicalResourceRegistry(901L, 4);
        ResourceRequestBuilder requestBuilder = new ResourceRequestBuilder(m_execution_identity,
                RenderingLimits.createDevelopmentDefaults());
        AssetVersion shaderVersion = new AssetVersion(
                new AssetVersionReference(new AssetIdentifier("test", "shader"), 1L),
                new ShaderAssetContent(List.of(), List.of()), List.of());

        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            RenderingOperationException failure = assertThrows(RenderingOperationException.class,
                    () -> preparer.prepareVersions(List.of(shaderVersion), transaction,
                            requestBuilder));
            assertTrue(failure.getMessage().contains("test:shader")
                    || failure.getMessage().contains("shader"));
        }
    }
}
