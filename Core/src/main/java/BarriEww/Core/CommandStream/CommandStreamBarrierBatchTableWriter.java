package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one BarrierBatchTable section (schema v0.1): an 8-byte header (batchCount,
 * zero reserved flags), a 24-byte directory record per batch, then each batch's
 * barrier records (global records first, buffer records after them, image records last) packed in add order.
 * The returned batch slots are what ExecuteBarrierBatch commands reference. Masks use
 * synchronization2 semantics (CommandStreamPipelineStage / CommandStreamMemoryAccess);
 * empty stage masks fail fast here, mirroring the native validator's ZeroStageMask
 * rule (authoring errors shifted left).
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment (Arena-owned,
 *          §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamBarrierBatchTableWriter {

    /** byteCount sentinel meaning "from byteOffset to the end of the buffer". */
    public static final long m_whole_byte_count = 0xFFFFFFFFFFFFFFFFL;

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_unaligned_little_endian_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    /**
     * @note ThreadSafety: Immutable value class; thread-safe.
     * One global memory barrier (synchronization2 masks).
     */
    public static final class GlobalBarrierDescription {
        private final long m_source_stage_mask;
        private final long m_source_access_mask;
        private final long m_destination_stage_mask;
        private final long m_destination_access_mask;

        public GlobalBarrierDescription(long sourceStageMask, long sourceAccessMask, long destinationStageMask, long destinationAccessMask) {
            m_source_stage_mask = sourceStageMask;
            m_source_access_mask = sourceAccessMask;
            m_destination_stage_mask = destinationStageMask;
            m_destination_access_mask = destinationAccessMask;
        }

        public long sourceStageMask() {
            return m_source_stage_mask;
        }

        public long sourceAccessMask() {
            return m_source_access_mask;
        }

        public long destinationStageMask() {
            return m_destination_stage_mask;
        }

        public long destinationAccessMask() {
            return m_destination_access_mask;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof GlobalBarrierDescription otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_source_stage_mask, otherValue.m_source_stage_mask) && java.util.Objects.equals(m_source_access_mask, otherValue.m_source_access_mask) && java.util.Objects.equals(m_destination_stage_mask, otherValue.m_destination_stage_mask) && java.util.Objects.equals(m_destination_access_mask, otherValue.m_destination_access_mask);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_source_stage_mask, m_source_access_mask, m_destination_stage_mask, m_destination_access_mask);
        }

        @Override
        public String toString() {
            return "GlobalBarrierDescription[" + "sourceStageMask=" + m_source_stage_mask + ", " + "sourceAccessMask=" + m_source_access_mask + ", " + "destinationStageMask=" + m_destination_stage_mask + ", " + "destinationAccessMask=" + m_destination_access_mask + "]";
        }
    }

    /**
     * @note ThreadSafety: Immutable value class; thread-safe.
     * One buffer memory barrier: synchronization2 masks plus the buffer slot and byte
     * range (byteCount of m_whole_byte_count mirrors Vulkan's VK_WHOLE_SIZE).
     */
    public static final class BufferBarrierDescription {
        private final long m_source_stage_mask;
        private final long m_source_access_mask;
        private final long m_destination_stage_mask;
        private final long m_destination_access_mask;
        private final int m_buffer_slot;
        private final long m_byte_offset;
        private final long m_byte_count;

        public BufferBarrierDescription(long sourceStageMask, long sourceAccessMask, long destinationStageMask, long destinationAccessMask, int bufferSlot, long byteOffset, long byteCount) {
            m_source_stage_mask = sourceStageMask;
            m_source_access_mask = sourceAccessMask;
            m_destination_stage_mask = destinationStageMask;
            m_destination_access_mask = destinationAccessMask;
            m_buffer_slot = bufferSlot;
            m_byte_offset = byteOffset;
            m_byte_count = byteCount;
        }

        public long sourceStageMask() {
            return m_source_stage_mask;
        }

        public long sourceAccessMask() {
            return m_source_access_mask;
        }

        public long destinationStageMask() {
            return m_destination_stage_mask;
        }

        public long destinationAccessMask() {
            return m_destination_access_mask;
        }

        public int bufferSlot() {
            return m_buffer_slot;
        }

        public long byteOffset() {
            return m_byte_offset;
        }

        public long byteCount() {
            return m_byte_count;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof BufferBarrierDescription otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_source_stage_mask, otherValue.m_source_stage_mask) && java.util.Objects.equals(m_source_access_mask, otherValue.m_source_access_mask) && java.util.Objects.equals(m_destination_stage_mask, otherValue.m_destination_stage_mask) && java.util.Objects.equals(m_destination_access_mask, otherValue.m_destination_access_mask) && java.util.Objects.equals(m_buffer_slot, otherValue.m_buffer_slot) && java.util.Objects.equals(m_byte_offset, otherValue.m_byte_offset) && java.util.Objects.equals(m_byte_count, otherValue.m_byte_count);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_source_stage_mask, m_source_access_mask, m_destination_stage_mask, m_destination_access_mask, m_buffer_slot, m_byte_offset, m_byte_count);
        }

        @Override
        public String toString() {
            return "BufferBarrierDescription[" + "sourceStageMask=" + m_source_stage_mask + ", " + "sourceAccessMask=" + m_source_access_mask + ", " + "destinationStageMask=" + m_destination_stage_mask + ", " + "destinationAccessMask=" + m_destination_access_mask + ", " + "bufferSlot=" + m_buffer_slot + ", " + "byteOffset=" + m_byte_offset + ", " + "byteCount=" + m_byte_count + "]";
        }
    }

    /** Count sentinel meaning "all remaining mip levels/array layers from the base". */
    public static final int m_remaining_count = 0xFFFFFFFF;

    /**
     * @note ThreadSafety: Immutable value class; thread-safe.
     * One image memory barrier: synchronization2 masks, the image slot, a neutral
     * aspect mask (CommandStreamImageAspect bits), the neutral layout transition
     * (CommandStreamImageLayout raw values) and the subresource range (counts of
     * m_remaining_count mirror Vulkan's VK_REMAINING_*).
     */
    public static final class ImageBarrierDescription {
        private final long m_source_stage_mask;
        private final long m_source_access_mask;
        private final long m_destination_stage_mask;
        private final long m_destination_access_mask;
        private final int m_image_slot;
        private final int m_aspect_mask_value;
        private final int m_old_layout_value;
        private final int m_new_layout_value;
        private final int m_base_mip_level;
        private final int m_mip_level_count;
        private final int m_base_array_layer;
        private final int m_array_layer_count;

        public ImageBarrierDescription(long sourceStageMask, long sourceAccessMask, long destinationStageMask, long destinationAccessMask, int imageSlot, int aspectMaskValue, int oldLayoutValue, int newLayoutValue, int baseMipLevel, int mipLevelCount, int baseArrayLayer, int arrayLayerCount) {
            m_source_stage_mask = sourceStageMask;
            m_source_access_mask = sourceAccessMask;
            m_destination_stage_mask = destinationStageMask;
            m_destination_access_mask = destinationAccessMask;
            m_image_slot = imageSlot;
            m_aspect_mask_value = aspectMaskValue;
            m_old_layout_value = oldLayoutValue;
            m_new_layout_value = newLayoutValue;
            m_base_mip_level = baseMipLevel;
            m_mip_level_count = mipLevelCount;
            m_base_array_layer = baseArrayLayer;
            m_array_layer_count = arrayLayerCount;
        }

        public long sourceStageMask() {
            return m_source_stage_mask;
        }

        public long sourceAccessMask() {
            return m_source_access_mask;
        }

        public long destinationStageMask() {
            return m_destination_stage_mask;
        }

        public long destinationAccessMask() {
            return m_destination_access_mask;
        }

        public int imageSlot() {
            return m_image_slot;
        }

        public int aspectMaskValue() {
            return m_aspect_mask_value;
        }

        public int oldLayoutValue() {
            return m_old_layout_value;
        }

        public int newLayoutValue() {
            return m_new_layout_value;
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
            if (!(other instanceof ImageBarrierDescription otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_source_stage_mask, otherValue.m_source_stage_mask) && java.util.Objects.equals(m_source_access_mask, otherValue.m_source_access_mask) && java.util.Objects.equals(m_destination_stage_mask, otherValue.m_destination_stage_mask) && java.util.Objects.equals(m_destination_access_mask, otherValue.m_destination_access_mask) && java.util.Objects.equals(m_image_slot, otherValue.m_image_slot) && java.util.Objects.equals(m_aspect_mask_value, otherValue.m_aspect_mask_value) && java.util.Objects.equals(m_old_layout_value, otherValue.m_old_layout_value) && java.util.Objects.equals(m_new_layout_value, otherValue.m_new_layout_value) && java.util.Objects.equals(m_base_mip_level, otherValue.m_base_mip_level) && java.util.Objects.equals(m_mip_level_count, otherValue.m_mip_level_count) && java.util.Objects.equals(m_base_array_layer, otherValue.m_base_array_layer) && java.util.Objects.equals(m_array_layer_count, otherValue.m_array_layer_count);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_source_stage_mask, m_source_access_mask, m_destination_stage_mask, m_destination_access_mask, m_image_slot, m_aspect_mask_value, m_old_layout_value, m_new_layout_value, m_base_mip_level, m_mip_level_count, m_base_array_layer, m_array_layer_count);
        }

        @Override
        public String toString() {
            return "ImageBarrierDescription[" + "sourceStageMask=" + m_source_stage_mask + ", " + "sourceAccessMask=" + m_source_access_mask + ", " + "destinationStageMask=" + m_destination_stage_mask + ", " + "destinationAccessMask=" + m_destination_access_mask + ", " + "imageSlot=" + m_image_slot + ", " + "aspectMaskValue=" + m_aspect_mask_value + ", " + "oldLayoutValue=" + m_old_layout_value + ", " + "newLayoutValue=" + m_new_layout_value + ", " + "baseMipLevel=" + m_base_mip_level + ", " + "mipLevelCount=" + m_mip_level_count + ", " + "baseArrayLayer=" + m_base_array_layer + ", " + "arrayLayerCount=" + m_array_layer_count + "]";
        }
    }

    /** One collected batch: its barrier descriptions in emission order. */
    private static final class PendingBatch {
        private final List<GlobalBarrierDescription> m_global_barriers;
        private final List<BufferBarrierDescription> m_buffer_barriers;
        private final List<ImageBarrierDescription> m_image_barriers;

        public PendingBatch(List<GlobalBarrierDescription> globalBarriers, List<BufferBarrierDescription> bufferBarriers, List<ImageBarrierDescription> imageBarriers) {
            m_global_barriers = globalBarriers;
            m_buffer_barriers = bufferBarriers;
            m_image_barriers = imageBarriers;
        }

        public List<GlobalBarrierDescription> globalBarriers() {
            return m_global_barriers;
        }

        public List<BufferBarrierDescription> bufferBarriers() {
            return m_buffer_barriers;
        }

        public List<ImageBarrierDescription> imageBarriers() {
            return m_image_barriers;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingBatch otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_global_barriers, otherValue.m_global_barriers) && java.util.Objects.equals(m_buffer_barriers, otherValue.m_buffer_barriers) && java.util.Objects.equals(m_image_barriers, otherValue.m_image_barriers);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_global_barriers, m_buffer_barriers, m_image_barriers);
        }

        @Override
        public String toString() {
            return "PendingBatch[" + "globalBarriers=" + m_global_barriers + ", " + "bufferBarriers=" + m_buffer_barriers + ", " + "imageBarriers=" + m_image_barriers + "]";
        }
    }

    private final List<PendingBatch> m_pending_batches = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one barrier batch without image barriers (convenience overload).
     *
     * @param List<GlobalBarrierDescription> globalBarriers The batch's global barriers
     * @param List<BufferBarrierDescription> bufferBarriers The batch's buffer barriers
     * @return int The batch slot ExecuteBarrierBatch commands reference
     * @throws IllegalArgumentException When any barrier violates the schema rules
     */
    public int addBatch(List<GlobalBarrierDescription> globalBarriers,
                        List<BufferBarrierDescription> bufferBarriers) {
        return addBatch(globalBarriers, bufferBarriers, List.of());
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one barrier batch and returns its slot number.
     *
     * @param List<GlobalBarrierDescription> globalBarriers The batch's global barriers
     * @param List<BufferBarrierDescription> bufferBarriers The batch's buffer barriers
     * @param List<ImageBarrierDescription> imageBarriers The batch's image barriers
     * @return int The batch slot ExecuteBarrierBatch commands reference
     * @throws IllegalArgumentException When any barrier has an empty source or
     *         destination stage mask, a negative slot, or an image barrier with a
     *         zero mip/layer count
     */
    public int addBatch(List<GlobalBarrierDescription> globalBarriers,
                        List<BufferBarrierDescription> bufferBarriers,
                        List<ImageBarrierDescription> imageBarriers) {
        for (GlobalBarrierDescription globalBarrier : globalBarriers) {
            if (globalBarrier.sourceStageMask() == 0 || globalBarrier.destinationStageMask() == 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: global barrier with an empty"
                                + " stage mask");
            }
        }
        for (BufferBarrierDescription bufferBarrier : bufferBarriers) {
            if (bufferBarrier.sourceStageMask() == 0 || bufferBarrier.destinationStageMask() == 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: buffer barrier with an empty"
                                + " stage mask");
            }
            if (bufferBarrier.bufferSlot() < 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: negative bufferSlot "
                                + bufferBarrier.bufferSlot());
            }
        }
        for (ImageBarrierDescription imageBarrier : imageBarriers) {
            if (imageBarrier.sourceStageMask() == 0 || imageBarrier.destinationStageMask() == 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: image barrier with an empty"
                                + " stage mask");
            }
            if (imageBarrier.imageSlot() < 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: negative imageSlot "
                                + imageBarrier.imageSlot());
            }
            if (imageBarrier.mipLevelCount() == 0 || imageBarrier.arrayLayerCount() == 0) {
                throw new IllegalArgumentException(
                        "CommandStreamBarrierBatchTableWriter: image barrier with a zero"
                                + " mip level or array layer count");
            }
        }
        m_pending_batches.add(new PendingBatch(List.copyOf(globalBarriers),
                List.copyOf(bufferBarriers), List.copyOf(imageBarriers)));
        return m_pending_batches.size() - 1;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header, directory and packed barrier records; always a multiple of 8
     */
    public long requiredByteSize() {
        long totalByteSize = 8L + 24L * m_pending_batches.size();
        for (PendingBatch pendingBatch : m_pending_batches) {
            totalByteSize += 32L * pendingBatch.globalBarriers().size()
                    + 56L * pendingBatch.bufferBarriers().size()
                    + 64L * pendingBatch.imageBarriers().size();
        }
        return totalByteSize;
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
                    "CommandStreamBarrierBatchTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_batches.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long directoryOffset = 8;
        long recordsOffset = 8L + 24L * m_pending_batches.size();
        for (PendingBatch pendingBatch : m_pending_batches) {
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset,
                    pendingBatch.globalBarriers().size());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 4,
                    pendingBatch.bufferBarriers().size());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 8,
                    pendingBatch.imageBarriers().size());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 12, 0);
            targetSegment.set(m_unaligned_little_endian_long_layout, directoryOffset + 16,
                    recordsOffset);
            directoryOffset += 24;

            for (GlobalBarrierDescription globalBarrier : pendingBatch.globalBarriers()) {
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset,
                        globalBarrier.sourceStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 8,
                        globalBarrier.sourceAccessMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 16,
                        globalBarrier.destinationStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 24,
                        globalBarrier.destinationAccessMask());
                recordsOffset += 32;
            }
            for (BufferBarrierDescription bufferBarrier : pendingBatch.bufferBarriers()) {
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset,
                        bufferBarrier.sourceStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 8,
                        bufferBarrier.sourceAccessMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 16,
                        bufferBarrier.destinationStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 24,
                        bufferBarrier.destinationAccessMask());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 32,
                        bufferBarrier.bufferSlot());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 36, 0);
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 40,
                        bufferBarrier.byteOffset());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 48,
                        bufferBarrier.byteCount());
                recordsOffset += 56;
            }
            for (ImageBarrierDescription imageBarrier : pendingBatch.imageBarriers()) {
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset,
                        imageBarrier.sourceStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 8,
                        imageBarrier.sourceAccessMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 16,
                        imageBarrier.destinationStageMask());
                targetSegment.set(m_unaligned_little_endian_long_layout, recordsOffset + 24,
                        imageBarrier.destinationAccessMask());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 32,
                        imageBarrier.imageSlot());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 36,
                        imageBarrier.aspectMaskValue());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 40,
                        imageBarrier.oldLayoutValue());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 44,
                        imageBarrier.newLayoutValue());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 48,
                        imageBarrier.baseMipLevel());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 52,
                        imageBarrier.mipLevelCount());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 56,
                        imageBarrier.baseArrayLayer());
                targetSegment.set(m_unaligned_little_endian_integer_layout, recordsOffset + 60,
                        imageBarrier.arrayLayerCount());
                recordsOffset += 64;
            }
        }
        return totalByteSize;
    }
}
