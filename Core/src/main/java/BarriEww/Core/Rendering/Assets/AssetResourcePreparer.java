package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance per execution; every call runs on the coordination thread
 * inside that execution's resource edit transaction.
 * Turns the asset versions of one snapshot into resource requests and upload candidates before any
 * pass preparation runs, so consumers only declare shader reads and the explicit upload producer
 * owns every write. Handles are issued once per asset in this execution and reused, so two
 * consumers that share a texture register and upload it exactly once.
 */
public final class AssetResourcePreparer {
    private final long m_upload_pass_identifier;
    private final Map<AssetIdentifier, PreparedAssetResources> m_prepared_by_asset =
            new LinkedHashMap<>();

    /**
     * @param long uploadPassIdentifier Explicit upload producer that will own every candidate
     * @throws IllegalArgumentException When the pass identity is not positive
     */
    public AssetResourcePreparer(long uploadPassIdentifier) {
        if (uploadPassIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "uploadPassIdentifier must be positive: " + uploadPassIdentifier);
        }
        m_upload_pass_identifier = uploadPassIdentifier;
    }

    /**
     * @return List<PreparedAssetResources> Prepared assets in snapshot order
     */
    public List<PreparedAssetResources> getPreparedAssets() {
        return List.copyOf(m_prepared_by_asset.values());
    }

    /**
     * @note ThreadSafety: Coordination thread; runs before any helper preparation.
     * Registers one image per texture asset, declares its initial content ranges and adds one
     * buffer-to-image upload per initial content block, all owned by the upload producer pass.
     *
     * @param AssetSnapshot assetSnapshot Assets selected for this execution
     * @param ResourceEditTransaction resourceTransaction Transaction of this execution
     * @param ResourceRequestBuilder requestBuilder Builder that collects the requirements
     * @throws RenderingOperationException When an asset cannot be prepared at all
     */
    public void prepare(AssetSnapshot assetSnapshot, ResourceEditTransaction resourceTransaction,
                        ResourceRequestBuilder requestBuilder) throws RenderingOperationException {
        Objects.requireNonNull(assetSnapshot, "assetSnapshot");
        prepareVersions(assetSnapshot.getVersions(), resourceTransaction, requestBuilder);
    }

    /**
     * @note ThreadSafety: Coordination thread; runs before any helper preparation.
     * Same contract as {@link #prepare}, over an explicit version list so the coordinator can also
     * prepare versions it collected itself.
     *
     * @param List<AssetVersion> assetVersions Selected versions, in any order
     * @param ResourceEditTransaction resourceTransaction Transaction of this execution
     * @param ResourceRequestBuilder requestBuilder Builder that collects the requirements
     * @throws RenderingOperationException When an asset cannot be prepared at all
     */
    public void prepareVersions(List<AssetVersion> assetVersions,
                                ResourceEditTransaction resourceTransaction,
                                ResourceRequestBuilder requestBuilder)
            throws RenderingOperationException {
        Objects.requireNonNull(assetVersions, "assetVersions");
        Objects.requireNonNull(resourceTransaction, "resourceTransaction");
        Objects.requireNonNull(requestBuilder, "requestBuilder");
        for (AssetVersion assetVersion : assetVersions) {
            AssetIdentifier assetIdentifier = assetVersion.getReference().getAssetIdentifier();
            if (m_prepared_by_asset.containsKey(assetIdentifier)) {
                continue;
            }
            AssetContent content = assetVersion.getContent();
            if (content instanceof TextureAssetContent textureContent) {
                m_prepared_by_asset.put(assetIdentifier,
                        prepareTexture(assetIdentifier, assetVersion, textureContent,
                                resourceTransaction, requestBuilder));
            } else if (content instanceof MeshAssetContent meshContent) {
                m_prepared_by_asset.put(assetIdentifier,
                        prepareMesh(assetIdentifier, assetVersion, meshContent,
                                resourceTransaction, requestBuilder));
            } else {
                throw failure(RenderingErrorCode.UNSUPPORTED_CAPABILITY, assetIdentifier,
                        "asset content type has no resource preparation: "
                                + content.getAssetType());
            }
        }
    }

    private PreparedAssetResources prepareTexture(AssetIdentifier assetIdentifier,
                                                  AssetVersion assetVersion,
                                                  TextureAssetContent textureContent,
                                                  ResourceEditTransaction resourceTransaction,
                                                  ResourceRequestBuilder requestBuilder)
            throws RenderingOperationException {
        List<ResourceRange> initialRanges = new ArrayList<>();
        for (TextureUploadContent uploadContent : textureContent.getInitialUploads()) {
            initialRanges.add(uploadContent.getRange());
        }
        ResourceHandle handle = resourceTransaction.create(textureContent.getDescription(),
                List.of(), initialRanges);
        requestBuilder.addResource(new ResourceRequestEntry(handle,
                assetVersion.getReference().getContentVersion(),
                assetVersion.getReference().getContentVersion(),
                textureContent.getDescription(), initialRanges, List.of(), 0L));
        List<ResourceUpload> uploads = new ArrayList<>();
        for (TextureUploadContent uploadContent : textureContent.getInitialUploads()) {
            long uploadIdentifier = requestBuilder.allocateUploadIdentifier();
            ResourceUpload upload = new ResourceUpload(uploadIdentifier, handle,
                    uploadContent.getRange(), ResourceUploadKind.BUFFER_IMAGE_COPY,
                    uploadContent.getBytes(), uploadContent.getRowPitchBytes(),
                    uploadContent.getImagePitchBytes(), m_upload_pass_identifier);
            requestBuilder.addUpload(upload);
            uploads.add(upload);
        }
        return new PreparedAssetResources(assetIdentifier, handle, uploads, List.of());
    }

    private PreparedAssetResources prepareMesh(AssetIdentifier assetIdentifier,
                                               AssetVersion assetVersion,
                                               MeshAssetContent meshContent,
                                               ResourceEditTransaction resourceTransaction,
                                               ResourceRequestBuilder requestBuilder)
            throws RenderingOperationException {
        List<PreparedAssetResources.PreparedBuffer> buffers = new ArrayList<>();
        buffers.add(createBuffer(assetIdentifier, assetVersion, meshContent.getVertexBytes(),
                4L, resourceTransaction, requestBuilder));
        if (meshContent.getIndexBytes().length > 0) {
            buffers.add(createBuffer(assetIdentifier, assetVersion, meshContent.getIndexBytes(),
                    4L, resourceTransaction, requestBuilder));
        }
        return new PreparedAssetResources(assetIdentifier,
                buffers.get(0).getResourceHandle(), List.of(), buffers);
    }

    private PreparedAssetResources.PreparedBuffer createBuffer(
            AssetIdentifier assetIdentifier, AssetVersion assetVersion, byte[] contentBytes,
            long alignment, ResourceEditTransaction resourceTransaction,
            ResourceRequestBuilder requestBuilder) throws RenderingOperationException {
        BufferResourceDescription description = new BufferResourceDescription(
                BarriEww.Core.Rendering.Resources.ResourceOwnership.TRANSIENT,
                contentBytes.length, alignment,
                BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                java.util.Set.of(BarriEww.Core.Rendering.Resources.ResourceUsage
                        .TRANSFER_DESTINATION, BarriEww.Core.Rendering.Resources.ResourceUsage
                        .VERTEX));
        ResourceRange range = ResourceRange.createBufferRange(0L, contentBytes.length);
        ResourceHandle handle = resourceTransaction.create(description, List.of(),
                List.of(range));
        requestBuilder.addResource(new ResourceRequestEntry(handle,
                assetVersion.getReference().getContentVersion(),
                assetVersion.getReference().getContentVersion(), description, List.of(range),
                List.of(), 0L));
        long uploadIdentifier = requestBuilder.allocateUploadIdentifier();
        requestBuilder.addUpload(new ResourceUpload(uploadIdentifier, handle, range,
                ResourceUploadKind.HOST_WRITE, contentBytes, 0L, 0L, m_upload_pass_identifier));
        return new PreparedAssetResources.PreparedBuffer(handle, uploadIdentifier);
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                AssetIdentifier assetIdentifier, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode, null, 0L, null,
                "prepareAssetResources", detail + " (" + assetIdentifier + ")", null));
    }
}
