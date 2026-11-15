package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one ImageViewHandleTable section (schema v0.1, mirrored by the native
 * CommandStreamImageViewHandleTableValidator): an 8-byte header (entryCount, zero
 * reserved flags) followed by fixed 32-byte entries. Every entry describes one static
 * view of an ImageHandleTable source slot. The native loader performs source-table,
 * Vulkan compatibility and materialization checks; this writer validates only the
 * fields that can be checked without the source table. v0.1 supports only 1D, 2D and
 * 3D non-array views, so arrayLayerCount is exactly one.
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment
 *          (Arena-owned, §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamImageViewHandleTableWriter {

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    /** One collected image-view description. */
    private static final class PendingImageViewEntry {
        private final int m_image_slot;
        private final CommandStreamImageViewKind m_image_view_kind;
        private final CommandStreamImageFormat m_image_format;
        private final int m_aspect_mask_value;
        private final int m_base_mip_level;
        private final int m_mip_level_count;
        private final int m_base_array_layer;
        private final int m_array_layer_count;

        public PendingImageViewEntry(int imageSlot, CommandStreamImageViewKind imageViewKind, CommandStreamImageFormat imageFormat, int aspectMaskValue, int baseMipLevel, int mipLevelCount, int baseArrayLayer, int arrayLayerCount) {
            m_image_slot = imageSlot;
            m_image_view_kind = imageViewKind;
            m_image_format = imageFormat;
            m_aspect_mask_value = aspectMaskValue;
            m_base_mip_level = baseMipLevel;
            m_mip_level_count = mipLevelCount;
            m_base_array_layer = baseArrayLayer;
            m_array_layer_count = arrayLayerCount;
        }

        public int imageSlot() {
            return m_image_slot;
        }

        public CommandStreamImageViewKind imageViewKind() {
            return m_image_view_kind;
        }

        public CommandStreamImageFormat imageFormat() {
            return m_image_format;
        }

        public int aspectMaskValue() {
            return m_aspect_mask_value;
        }

        public int baseMipLevel() {
            return m_base_mip_level;
        }

        public int mipLevelCount() {
            return m_mip_level_count;
        }

        public int baseArrayLayer() {
            return m_base_array_layer;
        }

        public int arrayLayerCount() {
            return m_array_layer_count;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingImageViewEntry otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_image_slot, otherValue.m_image_slot) && java.util.Objects.equals(m_image_view_kind, otherValue.m_image_view_kind) && java.util.Objects.equals(m_image_format, otherValue.m_image_format) && java.util.Objects.equals(m_aspect_mask_value, otherValue.m_aspect_mask_value) && java.util.Objects.equals(m_base_mip_level, otherValue.m_base_mip_level) && java.util.Objects.equals(m_mip_level_count, otherValue.m_mip_level_count) && java.util.Objects.equals(m_base_array_layer, otherValue.m_base_array_layer) && java.util.Objects.equals(m_array_layer_count, otherValue.m_array_layer_count);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_image_slot, m_image_view_kind, m_image_format, m_aspect_mask_value, m_base_mip_level, m_mip_level_count, m_base_array_layer, m_array_layer_count);
        }

        @Override
        public String toString() {
            return "PendingImageViewEntry[" + "imageSlot=" + m_image_slot + ", " + "imageViewKind=" + m_image_view_kind + ", " + "imageFormat=" + m_image_format + ", " + "aspectMaskValue=" + m_aspect_mask_value + ", " + "baseMipLevel=" + m_base_mip_level + ", " + "mipLevelCount=" + m_mip_level_count + ", " + "baseArrayLayer=" + m_base_array_layer + ", " + "arrayLayerCount=" + m_array_layer_count + "]";
        }
    }

    private final List<PendingImageViewEntry> m_pending_entries = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one static non-array image view and returns its slot number. Source
     * image existence, binding, format/kind compatibility and subresource bounds are
     * verified when native materialization joins this table with ImageHandleTable.
     *
     * @param int imageSlot Source ImageHandleTable slot; must be non-negative
     * @param CommandStreamImageViewKind imageViewKind View dimensionality; must not be
     *        null
     * @param CommandStreamImageFormat imageFormat View format; must not be null
     * @param int aspectMaskValue Non-empty mask of CommandStreamImageAspect bits only
     * @param int baseMipLevel First source mip level; must be non-negative
     * @param int mipLevelCount Explicit mip level count; must be positive
     * @param int baseArrayLayer First source array layer; must be non-negative and zero
     *        for a 3D view
     * @param int arrayLayerCount v0.1 requires exactly one non-array view layer
     * @return int The assigned ImageViewHandleTable slot
     * @throws IllegalArgumentException When any authoring-local argument violates the
     *         v0.1 schema
     */
    public int addImageView(int imageSlot, CommandStreamImageViewKind imageViewKind,
                            CommandStreamImageFormat imageFormat, int aspectMaskValue,
                            int baseMipLevel, int mipLevelCount, int baseArrayLayer,
                            int arrayLayerCount) {
        if (imageSlot < 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: negative imageSlot " + imageSlot);
        }
        if (imageViewKind == null) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: imageViewKind must not be null");
        }
        if (imageFormat == null) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: imageFormat must not be null");
        }
        if (aspectMaskValue == 0
                || (aspectMaskValue & ~CommandStreamImageAspect.m_all_known_aspect_flags) != 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: aspectMaskValue 0x"
                            + Integer.toHexString(aspectMaskValue)
                            + " must be non-empty and contain only assigned bits");
        }
        if (baseMipLevel < 0 || mipLevelCount <= 0 || baseArrayLayer < 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: subresource bases must be"
                            + " non-negative and mipLevelCount must be positive");
        }
        if (imageViewKind == CommandStreamImageViewKind.THREE_DIMENSIONAL
                && baseArrayLayer != 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: 3D views must begin at"
                            + " array layer zero");
        }
        if (arrayLayerCount != 1) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: v0.1 supports only"
                            + " non-array views with exactly one array layer");
        }

        m_pending_entries.add(new PendingImageViewEntry(imageSlot, imageViewKind, imageFormat,
                aspectMaskValue, baseMipLevel, mipLevelCount, baseArrayLayer,
                arrayLayerCount));
        return m_pending_entries.size() - 1;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header plus 32 bytes per entry; always a multiple of 8
     */
    public long requiredByteSize() {
        return 8L + 32L * m_pending_entries.size();
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Emits the complete table into targetSegment. The writer keeps no emission state,
     * so writeTo may be called again.
     *
     * @param MemorySegment targetSegment Destination; must be at least
     *        requiredByteSize() bytes
     * @return long The emitted byte size (equal to requiredByteSize())
     * @throws IllegalArgumentException When targetSegment is smaller than
     *         requiredByteSize()
     * @warning MemoryOwnership: targetSegment is borrowed; see the class note.
     */
    public long writeTo(MemorySegment targetSegment) {
        long totalByteSize = requiredByteSize();
        if (targetSegment.byteSize() < totalByteSize) {
            throw new IllegalArgumentException(
                    "CommandStreamImageViewHandleTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_entries.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long entryOffset = 8;
        for (PendingImageViewEntry pendingEntry : m_pending_entries) {
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset,
                    pendingEntry.imageSlot());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 4,
                    pendingEntry.imageViewKind().rawImageViewKindValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 8,
                    pendingEntry.imageFormat().rawImageFormatValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 12,
                    pendingEntry.aspectMaskValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 16,
                    pendingEntry.baseMipLevel());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 20,
                    pendingEntry.mipLevelCount());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 24,
                    pendingEntry.baseArrayLayer());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 28,
                    pendingEntry.arrayLayerCount());
            entryOffset += 32;
        }
        return totalByteSize;
    }
}
