package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish into a request batch.
 * One declared upload: target leaf and range, delivery kind, owned bytes, pitches and the pass that
 * must produce it. It never names an undeclared producer.
 */
public final class ResourceUpload {
    private final long m_upload_identifier;
    private final ResourceHandle m_target_handle;
    private final ResourceRange m_target_range;
    private final ResourceUploadKind m_upload_kind;
    private final byte[] m_content_bytes;
    private final long m_row_pitch_bytes;
    private final long m_image_pitch_bytes;
    private final long m_declared_pass_identifier;

    /**
     * @param long uploadIdentifier Upload identity unique inside one execution; positive
     * @param ResourceHandle targetHandle Target leaf
     * @param ResourceRange targetRange Target range this upload fully covers
     * @param ResourceUploadKind uploadKind Delivery kind
     * @param byte[] contentBytes Owned bytes; non-empty
     * @param long rowPitchBytes Row pitch for image copies; zero for buffer uploads
     * @param long imagePitchBytes Image pitch for image copies; zero for buffer uploads
     * @param long declaredPassIdentifier Producer pass declared in the frozen plan; positive
     * @throws IllegalArgumentException When an identifier, range or byte count is invalid
     */
    public ResourceUpload(long uploadIdentifier, ResourceHandle targetHandle,
                          ResourceRange targetRange, ResourceUploadKind uploadKind,
                          byte[] contentBytes, long rowPitchBytes, long imagePitchBytes,
                          long declaredPassIdentifier) {
        if (uploadIdentifier <= 0L || declaredPassIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "Upload and producer pass identities must be positive");
        }
        Objects.requireNonNull(contentBytes, "contentBytes");
        if (contentBytes.length == 0) {
            throw new IllegalArgumentException("Upload content must not be empty");
        }
        if (rowPitchBytes < 0L || imagePitchBytes < 0L) {
            throw new IllegalArgumentException("Upload pitches must not be negative");
        }
        if (uploadKind == ResourceUploadKind.BUFFER_COPY && rowPitchBytes != 0L) {
            throw new IllegalArgumentException("Buffer copies carry no row pitch");
        }
        m_upload_identifier = uploadIdentifier;
        m_target_handle = Objects.requireNonNull(targetHandle, "targetHandle");
        m_target_range = Objects.requireNonNull(targetRange, "targetRange");
        m_upload_kind = Objects.requireNonNull(uploadKind, "uploadKind");
        m_content_bytes = contentBytes.clone();
        m_row_pitch_bytes = rowPitchBytes;
        m_image_pitch_bytes = imagePitchBytes;
        m_declared_pass_identifier = declaredPassIdentifier;
    }

    /**
     * @return long Upload identity unique inside one execution
     */
    public long getUploadIdentifier() {
        return m_upload_identifier;
    }

    /**
     * @return ResourceHandle Target leaf
     */
    public ResourceHandle getTargetHandle() {
        return m_target_handle;
    }

    /**
     * @return ResourceRange Target range
     */
    public ResourceRange getTargetRange() {
        return m_target_range;
    }

    /**
     * @return ResourceUploadKind Delivery kind
     */
    public ResourceUploadKind getUploadKind() {
        return m_upload_kind;
    }

    /**
     * @return byte[] Defensive copy of the upload bytes
     */
    public byte[] getContentBytes() {
        return m_content_bytes.clone();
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

    /**
     * @return long Producer pass declared in the frozen plan
     */
    public long getDeclaredPassIdentifier() {
        return m_declared_pass_identifier;
    }
}
