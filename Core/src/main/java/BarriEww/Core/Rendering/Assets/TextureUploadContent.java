package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Decoded pixel bytes for one texture subresource. It addresses a texture-local range; the logical
 * handle is assigned later when the resource is registered.
 */
public final class TextureUploadContent {
    private final ResourceRange m_range;
    private final byte[] m_bytes;
    private final long m_row_pitch_bytes;
    private final long m_image_pitch_bytes;

    /**
     * @param ResourceRange range Subresource range this content covers
     * @param byte[] bytes Pixel bytes; copied, non-empty
     * @param long rowPitchBytes Row pitch in bytes; non-negative
     * @param long imagePitchBytes Image pitch in bytes; non-negative
     * @throws IllegalArgumentException When the bytes are empty or a pitch is negative
     */
    public TextureUploadContent(ResourceRange range, byte[] bytes, long rowPitchBytes,
                                long imagePitchBytes) {
        m_range = Objects.requireNonNull(range, "range");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length == 0) {
            throw new IllegalArgumentException("Texture upload content must not be empty");
        }
        if (rowPitchBytes < 0L || imagePitchBytes < 0L) {
            throw new IllegalArgumentException("Texture pitches must not be negative");
        }
        m_bytes = bytes.clone();
        m_row_pitch_bytes = rowPitchBytes;
        m_image_pitch_bytes = imagePitchBytes;
    }

    /**
     * @return ResourceRange Subresource range this content covers
     */
    public ResourceRange getRange() {
        return m_range;
    }

    /**
     * @return byte[] Defensive copy of the pixel bytes
     */
    public byte[] getBytes() {
        return m_bytes.clone();
    }

    /**
     * @return long Row pitch in bytes
     */
    public long getRowPitchBytes() {
        return m_row_pitch_bytes;
    }

    /**
     * @return long Image pitch in bytes
     */
    public long getImagePitchBytes() {
        return m_image_pitch_bytes;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TextureUploadContent otherContent)) {
            return false;
        }
        return m_range.equals(otherContent.m_range)
                && m_row_pitch_bytes == otherContent.m_row_pitch_bytes
                && m_image_pitch_bytes == otherContent.m_image_pitch_bytes
                && java.util.Arrays.equals(m_bytes, otherContent.m_bytes);
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hash(m_range, m_row_pitch_bytes, m_image_pitch_bytes)
                + java.util.Arrays.hashCode(m_bytes);
    }

    @Override
    public String toString() {
        return "TextureUploadContent[" + m_range + ", " + m_bytes.length + " bytes, rowPitch="
                + m_row_pitch_bytes + "]";
    }
}
