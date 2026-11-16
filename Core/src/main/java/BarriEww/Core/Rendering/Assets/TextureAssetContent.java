package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Decoded texture content: its image description and the initial uploads that fill it. Content
 * never holds a logical handle; registration assigns one and builds resource uploads from it.
 */
public final class TextureAssetContent implements AssetContent {
    private final ImageResourceDescription m_description;
    private final List<TextureUploadContent> m_initial_uploads;

    /**
     * @param ImageResourceDescription description Complete image specification
     * @param List<TextureUploadContent> initialUploads Uploads that initialize the image
     */
    public TextureAssetContent(ImageResourceDescription description,
                               List<TextureUploadContent> initialUploads) {
        m_description = Objects.requireNonNull(description, "description");
        m_initial_uploads = List.copyOf(
                Objects.requireNonNull(initialUploads, "initialUploads"));
        for (TextureUploadContent uploadContent : m_initial_uploads) {
            description.validateRange(uploadContent.getRange());
        }
    }

    /**
     * @return AssetType Always TEXTURE
     */
    @Override
    public AssetType getAssetType() {
        return AssetType.TEXTURE;
    }

    /**
     * @return List<AssetIdentifier> Always the immutable empty list
     */
    @Override
    public List<AssetIdentifier> getDependencies() {
        return List.of();
    }

    /**
     * @return ImageResourceDescription Complete image specification
     */
    public ImageResourceDescription getDescription() {
        return m_description;
    }

    /**
     * @return List<TextureUploadContent> Immutable initial uploads
     */
    public List<TextureUploadContent> getInitialUploads() {
        return m_initial_uploads;
    }
}
