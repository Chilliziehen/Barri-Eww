package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * What asset preparation produced for one asset: its logical handle, the uploads that initialize it
 * and, for a mesh, the per-buffer handles. Consumers only declare reads; the upload producer owns
 * every write.
 */
public final class PreparedAssetResources {
    private final AssetIdentifier m_asset_identifier;
    private final ResourceHandle m_primary_handle;
    private final List<ResourceUpload> m_uploads;
    private final List<PreparedBuffer> m_buffers;

    /**
     * @param AssetIdentifier assetIdentifier Prepared asset
     * @param ResourceHandle primaryHandle Primary image or first buffer handle
     * @param List<ResourceUpload> uploads Uploads that initialize it
     * @param List<PreparedBuffer> buffers Mesh buffers, empty for a texture
     */
    public PreparedAssetResources(AssetIdentifier assetIdentifier, ResourceHandle primaryHandle,
                                  List<ResourceUpload> uploads, List<PreparedBuffer> buffers) {
        m_asset_identifier = Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        m_primary_handle = Objects.requireNonNull(primaryHandle, "primaryHandle");
        m_uploads = List.copyOf(Objects.requireNonNull(uploads, "uploads"));
        m_buffers = List.copyOf(Objects.requireNonNull(buffers, "buffers"));
    }

    /**
     * @return AssetIdentifier Prepared asset
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_asset_identifier;
    }

    /**
     * @return ResourceHandle Primary image or first buffer handle
     */
    public ResourceHandle getPrimaryHandle() {
        return m_primary_handle;
    }

    /**
     * @return List<ResourceUpload> Uploads that initialize this asset
     */
    public List<ResourceUpload> getUploads() {
        return m_uploads;
    }

    /**
     * @return List<PreparedBuffer> Mesh buffers, empty for a texture
     */
    public List<PreparedBuffer> getBuffers() {
        return m_buffers;
    }

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * One prepared mesh buffer: its handle and the upload identity that fills it.
     */
    public static final class PreparedBuffer {
        private final ResourceHandle m_resource_handle;
        private final long m_upload_identifier;

        /**
         * @param ResourceHandle resourceHandle Buffer handle
         * @param long uploadIdentifier Upload identity of its initial content
         */
        public PreparedBuffer(ResourceHandle resourceHandle, long uploadIdentifier) {
            m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
            m_upload_identifier = uploadIdentifier;
        }

        /**
         * @return ResourceHandle Buffer handle
         */
        public ResourceHandle getResourceHandle() {
            return m_resource_handle;
        }

        /**
         * @return long Upload identity of its initial content
         */
        public long getUploadIdentifier() {
            return m_upload_identifier;
        }
    }
}
