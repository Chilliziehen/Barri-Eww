package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one ImageHandleTable section (schema v0.1, mirrored by the native
 * CommandStreamImageHandleTableValidator): an 8-byte header (entryCount, zero reserved
 * flags) followed by fixed 40-byte entries. CREATED entries fully describe an image
 * the native loader creates (device-local, optimal tiling, initial layout UNDEFINED —
 * the compile-time barrier pass owns the first transition); IMPORTED entries name a
 * host-bound image (for example a Minecraft swapchain image) by import identifier.
 * Descriptive fields must be valid for both shapes (the host may verify a bound image
 * against them); only the non-empty usage rule is created-specific. Authoring mistakes
 * fail fast here instead of surfacing as native load-time validation errors.
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment (Arena-owned,
 *          §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamImageHandleTableWriter {

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    /** One collected entry (either created or imported shape). */
    private static final class PendingImageEntry {
        private final CommandStreamImageKind m_image_kind;
        private final CommandStreamImageFormat m_image_format;
        private final int m_width;
        private final int m_height;
        private final int m_depth;
        private final int m_mip_level_count;
        private final int m_array_layer_count;
        private final int m_sample_count_value;
        private final int m_usage_flags;
        private final int m_import_identifier;

        public PendingImageEntry(CommandStreamImageKind imageKind, CommandStreamImageFormat imageFormat, int width, int height, int depth, int mipLevelCount, int arrayLayerCount, int sampleCountValue, int usageFlags, int importIdentifier) {
            m_image_kind = imageKind;
            m_image_format = imageFormat;
            m_width = width;
            m_height = height;
            m_depth = depth;
            m_mip_level_count = mipLevelCount;
            m_array_layer_count = arrayLayerCount;
            m_sample_count_value = sampleCountValue;
            m_usage_flags = usageFlags;
            m_import_identifier = importIdentifier;
        }

        public CommandStreamImageKind imageKind() {
            return m_image_kind;
        }

        public CommandStreamImageFormat imageFormat() {
            return m_image_format;
        }

        public int width() {
            return m_width;
        }

        public int height() {
            return m_height;
        }

        public int depth() {
            return m_depth;
        }

        public int mipLevelCount() {
            return m_mip_level_count;
        }

        public int arrayLayerCount() {
            return m_array_layer_count;
        }

        public int sampleCountValue() {
            return m_sample_count_value;
        }

        public int usageFlags() {
            return m_usage_flags;
        }

        public int importIdentifier() {
            return m_import_identifier;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingImageEntry otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_image_kind, otherValue.m_image_kind) && java.util.Objects.equals(m_image_format, otherValue.m_image_format) && java.util.Objects.equals(m_width, otherValue.m_width) && java.util.Objects.equals(m_height, otherValue.m_height) && java.util.Objects.equals(m_depth, otherValue.m_depth) && java.util.Objects.equals(m_mip_level_count, otherValue.m_mip_level_count) && java.util.Objects.equals(m_array_layer_count, otherValue.m_array_layer_count) && java.util.Objects.equals(m_sample_count_value, otherValue.m_sample_count_value) && java.util.Objects.equals(m_usage_flags, otherValue.m_usage_flags) && java.util.Objects.equals(m_import_identifier, otherValue.m_import_identifier);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_image_kind, m_image_format, m_width, m_height, m_depth, m_mip_level_count, m_array_layer_count, m_sample_count_value, m_usage_flags, m_import_identifier);
        }

        @Override
        public String toString() {
            return "PendingImageEntry[" + "imageKind=" + m_image_kind + ", " + "imageFormat=" + m_image_format + ", " + "width=" + m_width + ", " + "height=" + m_height + ", " + "depth=" + m_depth + ", " + "mipLevelCount=" + m_mip_level_count + ", " + "arrayLayerCount=" + m_array_layer_count + ", " + "sampleCountValue=" + m_sample_count_value + ", " + "usageFlags=" + m_usage_flags + ", " + "importIdentifier=" + m_import_identifier + "]";
        }
    }

    private final List<PendingImageEntry> m_pending_entries = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one CREATED image description and returns its slot number.
     *
     * @param CommandStreamImageKind imageKind The image dimensionality
     * @param CommandStreamImageFormat imageFormat The neutral format
     * @param int width Texel width; must be positive
     * @param int height Texel height; must be positive
     * @param int depth Texel depth; must be positive (1 for 1D/2D images)
     * @param int mipLevelCount Number of mip levels; must be positive
     * @param int arrayLayerCount Number of array layers; must be positive and exactly
     *        1 for 3D images
     * @param int sampleCountValue Sample count; must be 1, 2, 4 or 8
     * @param int usageFlags OR-mask of CommandStreamImageUsage bits; must be non-zero
     *        and contain only assigned bits
     * @return int The slot number streams and barriers use to reference this image
     * @throws IllegalArgumentException When any argument violates the schema rules
     */
    public int addCreatedImage(CommandStreamImageKind imageKind,
                               CommandStreamImageFormat imageFormat, int width, int height,
                               int depth, int mipLevelCount, int arrayLayerCount,
                               int sampleCountValue, int usageFlags) {
        if (usageFlags == 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: created images need a non-empty"
                            + " usage mask");
        }
        return addEntry(imageKind, imageFormat, width, height, depth, mipLevelCount,
                arrayLayerCount, sampleCountValue, usageFlags, 0);
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one IMPORTED image reference and returns its slot number. The native
     * loader binds the actual handle under the identifier at load time; the provider
     * keeps ownership (§6.3). The descriptive fields must still be valid so the host
     * can verify the bound image against them.
     *
     * @param int importIdentifier The host-side binding identifier; must be non-zero
     * @param CommandStreamImageKind imageKind The image dimensionality
     * @param CommandStreamImageFormat imageFormat The neutral format
     * @param int width Texel width; must be positive
     * @param int height Texel height; must be positive
     * @param int depth Texel depth; must be positive
     * @param int mipLevelCount Number of mip levels; must be positive
     * @param int arrayLayerCount Number of array layers; must be positive and exactly
     *        1 for 3D images
     * @param int sampleCountValue Sample count; must be 1, 2, 4 or 8
     * @param int usageFlags OR-mask of CommandStreamImageUsage bits; may be zero
     * @return int The slot number streams and barriers use to reference this image
     * @throws IllegalArgumentException When any argument violates the schema rules
     */
    public int addImportedImage(int importIdentifier, CommandStreamImageKind imageKind,
                                CommandStreamImageFormat imageFormat, int width, int height,
                                int depth, int mipLevelCount, int arrayLayerCount,
                                int sampleCountValue, int usageFlags) {
        if (importIdentifier == 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: importIdentifier 0 is reserved"
                            + " for created entries");
        }
        return addEntry(imageKind, imageFormat, width, height, depth, mipLevelCount,
                arrayLayerCount, sampleCountValue, usageFlags, importIdentifier);
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header plus 40 bytes per entry; always a multiple of 8
     */
    public long requiredByteSize() {
        return 8L + 40L * m_pending_entries.size();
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
                    "CommandStreamImageHandleTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_entries.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long entryOffset = 8;
        for (PendingImageEntry pendingEntry : m_pending_entries) {
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset,
                    pendingEntry.imageKind().rawImageKindValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 4,
                    pendingEntry.imageFormat().rawImageFormatValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 8,
                    pendingEntry.width());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 12,
                    pendingEntry.height());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 16,
                    pendingEntry.depth());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 20,
                    pendingEntry.mipLevelCount());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 24,
                    pendingEntry.arrayLayerCount());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 28,
                    pendingEntry.sampleCountValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 32,
                    pendingEntry.usageFlags());
            targetSegment.set(m_unaligned_little_endian_integer_layout, entryOffset + 36,
                    pendingEntry.importIdentifier());
            entryOffset += 40;
        }
        return totalByteSize;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Shared field validation and collection for both entry shapes.
     *
     * @param CommandStreamImageKind imageKind The image dimensionality
     * @param CommandStreamImageFormat imageFormat The neutral format
     * @param int width Texel width
     * @param int height Texel height
     * @param int depth Texel depth
     * @param int mipLevelCount Number of mip levels
     * @param int arrayLayerCount Number of array layers
     * @param int sampleCountValue Sample count
     * @param int usageFlags OR-mask of CommandStreamImageUsage bits
     * @param int importIdentifier Zero for created entries, non-zero for imported
     * @return int The assigned slot number
     * @throws IllegalArgumentException When any field violates the schema rules
     */
    private int addEntry(CommandStreamImageKind imageKind,
                         CommandStreamImageFormat imageFormat, int width, int height,
                         int depth, int mipLevelCount, int arrayLayerCount,
                         int sampleCountValue, int usageFlags, int importIdentifier) {
        if (width <= 0 || height <= 0 || depth <= 0 || mipLevelCount <= 0
                || arrayLayerCount <= 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: dimensions and counts must be"
                            + " positive");
        }
        if (imageKind == CommandStreamImageKind.THREE_DIMENSIONAL && arrayLayerCount != 1) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: 3D images must have exactly one"
                            + " array layer");
        }
        boolean isPowerOfTwoSampleCount = sampleCountValue == 1 || sampleCountValue == 2
                || sampleCountValue == 4 || sampleCountValue == 8;
        if (!isPowerOfTwoSampleCount) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: sample count " + sampleCountValue
                            + " must be 1, 2, 4 or 8");
        }
        if ((usageFlags & ~CommandStreamImageUsage.m_all_known_usage_flags) != 0) {
            throw new IllegalArgumentException(
                    "CommandStreamImageHandleTableWriter: usage mask 0x"
                            + Integer.toHexString(usageFlags) + " contains unassigned bits");
        }
        m_pending_entries.add(new PendingImageEntry(imageKind, imageFormat, width, height,
                depth, mipLevelCount, arrayLayerCount, sampleCountValue, usageFlags,
                importIdentifier));
        return m_pending_entries.size() - 1;
    }
}
