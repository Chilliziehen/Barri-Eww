package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one RenderingTemplateTable section (schema v0.1, mirrored by the native
 * CommandStreamRenderingTemplateTableValidator): an 8-byte header (templateCount, zero
 * reserved flags), a 40-byte directory record per template, then each template's
 * attachment records (color records first, then one depth record when present) packed
 * in add order. Attachment regions start right after the directory, which is naturally
 * 8-byte aligned (header 8 + 40 per template, records 32 bytes each). A template with
 * neither a color nor a depth attachment, a zero render area or a zero layer count
 * fails fast here, mirroring the native validator (authoring errors shifted left).
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment (Arena-owned,
 *          §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamRenderingTemplateTableWriter {

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_unaligned_little_endian_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_unaligned_little_endian_float_layout =
            ValueLayout.JAVA_FLOAT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    /**
     * @note ThreadSafety: Immutable value class; thread-safe.
     * One rendering attachment: the source image-view slot, the layout it is in during
     * rendering, its load/store operations and a clear value. For a depth/stencil
     * attachment clearRed carries the depth clear and clearGreen's bits carry the u32
     * stencil clear (Float.intBitsToFloat).
     */
    public static final class AttachmentDescription {
        private final int m_image_view_slot;
        private final CommandStreamImageLayout m_image_layout;
        private final CommandStreamAttachmentLoadOperation m_load_op;
        private final CommandStreamAttachmentStoreOperation m_store_op;
        private final float m_clear_red;
        private final float m_clear_green;
        private final float m_clear_blue;
        private final float m_clear_alpha;

        public AttachmentDescription(int imageViewSlot, CommandStreamImageLayout imageLayout, CommandStreamAttachmentLoadOperation loadOp, CommandStreamAttachmentStoreOperation storeOp, float clearRed, float clearGreen, float clearBlue, float clearAlpha) {
            m_image_view_slot = imageViewSlot;
            m_image_layout = imageLayout;
            m_load_op = loadOp;
            m_store_op = storeOp;
            m_clear_red = clearRed;
            m_clear_green = clearGreen;
            m_clear_blue = clearBlue;
            m_clear_alpha = clearAlpha;
        }

        public int imageViewSlot() {
            return m_image_view_slot;
        }

        public CommandStreamImageLayout imageLayout() {
            return m_image_layout;
        }

        public CommandStreamAttachmentLoadOperation loadOperation() {
            return m_load_op;
        }

        public CommandStreamAttachmentStoreOperation storeOperation() {
            return m_store_op;
        }

        public float clearRed() {
            return m_clear_red;
        }

        public float clearGreen() {
            return m_clear_green;
        }

        public float clearBlue() {
            return m_clear_blue;
        }

        public float clearAlpha() {
            return m_clear_alpha;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof AttachmentDescription otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_image_view_slot, otherValue.m_image_view_slot) && java.util.Objects.equals(m_image_layout, otherValue.m_image_layout) && java.util.Objects.equals(m_load_op, otherValue.m_load_op) && java.util.Objects.equals(m_store_op, otherValue.m_store_op) && java.util.Objects.equals(m_clear_red, otherValue.m_clear_red) && java.util.Objects.equals(m_clear_green, otherValue.m_clear_green) && java.util.Objects.equals(m_clear_blue, otherValue.m_clear_blue) && java.util.Objects.equals(m_clear_alpha, otherValue.m_clear_alpha);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_image_view_slot, m_image_layout, m_load_op, m_store_op, m_clear_red, m_clear_green, m_clear_blue, m_clear_alpha);
        }

        @Override
        public String toString() {
            return "AttachmentDescription[" + "imageViewSlot=" + m_image_view_slot + ", " + "imageLayout=" + m_image_layout + ", " + "loadOp=" + m_load_op + ", " + "storeOp=" + m_store_op + ", " + "clearRed=" + m_clear_red + ", " + "clearGreen=" + m_clear_green + ", " + "clearBlue=" + m_clear_blue + ", " + "clearAlpha=" + m_clear_alpha + "]";
        }
    }

    /** One collected template: its geometry, layers and attachment records in order. */
    private static final class PendingTemplate {
        private final List<AttachmentDescription> m_color_attachments;
        private final Optional<AttachmentDescription> m_depth_attachment;
        private final int m_render_area_offset_x;
        private final int m_render_area_offset_y;
        private final int m_render_area_width;
        private final int m_render_area_height;
        private final int m_layer_count;
        private final int m_view_mask;

        public PendingTemplate(List<AttachmentDescription> colorAttachments, Optional<AttachmentDescription> depthAttachment, int renderAreaOffsetX, int renderAreaOffsetY, int renderAreaWidth, int renderAreaHeight, int layerCount, int viewMask) {
            m_color_attachments = colorAttachments;
            m_depth_attachment = depthAttachment;
            m_render_area_offset_x = renderAreaOffsetX;
            m_render_area_offset_y = renderAreaOffsetY;
            m_render_area_width = renderAreaWidth;
            m_render_area_height = renderAreaHeight;
            m_layer_count = layerCount;
            m_view_mask = viewMask;
        }

        public List<AttachmentDescription> colorAttachments() {
            return m_color_attachments;
        }

        public Optional<AttachmentDescription> depthAttachment() {
            return m_depth_attachment;
        }

        public int renderAreaOffsetX() {
            return m_render_area_offset_x;
        }

        public int renderAreaOffsetY() {
            return m_render_area_offset_y;
        }

        public int renderAreaWidth() {
            return m_render_area_width;
        }

        public int renderAreaHeight() {
            return m_render_area_height;
        }

        public int layerCount() {
            return m_layer_count;
        }

        public int viewMask() {
            return m_view_mask;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingTemplate otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_color_attachments, otherValue.m_color_attachments) && java.util.Objects.equals(m_depth_attachment, otherValue.m_depth_attachment) && java.util.Objects.equals(m_render_area_offset_x, otherValue.m_render_area_offset_x) && java.util.Objects.equals(m_render_area_offset_y, otherValue.m_render_area_offset_y) && java.util.Objects.equals(m_render_area_width, otherValue.m_render_area_width) && java.util.Objects.equals(m_render_area_height, otherValue.m_render_area_height) && java.util.Objects.equals(m_layer_count, otherValue.m_layer_count) && java.util.Objects.equals(m_view_mask, otherValue.m_view_mask);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_color_attachments, m_depth_attachment, m_render_area_offset_x, m_render_area_offset_y, m_render_area_width, m_render_area_height, m_layer_count, m_view_mask);
        }

        @Override
        public String toString() {
            return "PendingTemplate[" + "colorAttachments=" + m_color_attachments + ", " + "depthAttachment=" + m_depth_attachment + ", " + "renderAreaOffsetX=" + m_render_area_offset_x + ", " + "renderAreaOffsetY=" + m_render_area_offset_y + ", " + "renderAreaWidth=" + m_render_area_width + ", " + "renderAreaHeight=" + m_render_area_height + ", " + "layerCount=" + m_layer_count + ", " + "viewMask=" + m_view_mask + "]";
        }
    }

    private final List<PendingTemplate> m_pending_templates = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one rendering template and returns its slot number.
     *
     * @param List<AttachmentDescription> colorAttachments The color attachments in order
     * @param Optional<AttachmentDescription> depthAttachment The depth/stencil attachment,
     *        or empty when the template has none
     * @param int renderAreaOffsetX The render area x offset
     * @param int renderAreaOffsetY The render area y offset
     * @param int renderAreaWidth The render area width; must be positive
     * @param int renderAreaHeight The render area height; must be positive
     * @param int layerCount The number of layers rendered; must be positive
     * @param int viewMask The multiview view mask (0 for single-view)
     * @return int The template slot BeginRendering commands reference
     * @throws IllegalArgumentException When the template violates the schema rules
     */
    public int addTemplate(List<AttachmentDescription> colorAttachments,
                           Optional<AttachmentDescription> depthAttachment,
                           int renderAreaOffsetX, int renderAreaOffsetY,
                           int renderAreaWidth, int renderAreaHeight, int layerCount,
                           int viewMask) {
        if (colorAttachments.isEmpty() && depthAttachment.isEmpty()) {
            throw new IllegalArgumentException(
                    "CommandStreamRenderingTemplateTableWriter: a template needs at least"
                            + " one color or depth attachment");
        }
        if (renderAreaWidth <= 0 || renderAreaHeight <= 0) {
            throw new IllegalArgumentException(
                    "CommandStreamRenderingTemplateTableWriter: render area must be positive");
        }
        if (layerCount <= 0) {
            throw new IllegalArgumentException(
                    "CommandStreamRenderingTemplateTableWriter: layerCount must be positive");
        }
        m_pending_templates.add(new PendingTemplate(List.copyOf(colorAttachments),
                depthAttachment, renderAreaOffsetX, renderAreaOffsetY, renderAreaWidth,
                renderAreaHeight, layerCount, viewMask));
        return m_pending_templates.size() - 1;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header, directory and packed attachment records; always a multiple of 8
     */
    public long requiredByteSize() {
        long totalByteSize = 8L + 40L * m_pending_templates.size();
        for (PendingTemplate pendingTemplate : m_pending_templates) {
            long attachmentCount = pendingTemplate.colorAttachments().size()
                    + (pendingTemplate.depthAttachment().isPresent() ? 1L : 0L);
            totalByteSize += 32L * attachmentCount;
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
                    "CommandStreamRenderingTemplateTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_templates.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long directoryOffset = 8;
        long recordsOffset = 8L + 40L * m_pending_templates.size();
        for (PendingTemplate pendingTemplate : m_pending_templates) {
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset,
                    pendingTemplate.colorAttachments().size());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 4,
                    pendingTemplate.depthAttachment().isPresent() ? 1 : 0);
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 8,
                    pendingTemplate.renderAreaOffsetX());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 12,
                    pendingTemplate.renderAreaOffsetY());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 16,
                    pendingTemplate.renderAreaWidth());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 20,
                    pendingTemplate.renderAreaHeight());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 24,
                    pendingTemplate.layerCount());
            targetSegment.set(m_unaligned_little_endian_integer_layout, directoryOffset + 28,
                    pendingTemplate.viewMask());
            targetSegment.set(m_unaligned_little_endian_long_layout, directoryOffset + 32,
                    recordsOffset);
            directoryOffset += 40;

            for (AttachmentDescription colorAttachment : pendingTemplate.colorAttachments()) {
                recordsOffset = writeAttachmentRecord(targetSegment, recordsOffset,
                        colorAttachment);
            }
            if (pendingTemplate.depthAttachment().isPresent()) {
                recordsOffset = writeAttachmentRecord(targetSegment, recordsOffset,
                        pendingTemplate.depthAttachment().get());
            }
        }
        return totalByteSize;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Writes one 32-byte attachment record and returns the offset just after it.
     *
     * @param MemorySegment targetSegment The destination segment
     * @param long recordOffset The byte offset to write the record at
     * @param AttachmentDescription attachment The attachment to emit
     * @return long The offset immediately after the written record
     */
    private long writeAttachmentRecord(MemorySegment targetSegment, long recordOffset,
                                       AttachmentDescription attachment) {
        targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset,
                attachment.imageViewSlot());
        targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 4,
                attachment.imageLayout().rawImageLayoutValue());
        targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 8,
                attachment.loadOperation().rawLoadOperationValue());
        targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 12,
                attachment.storeOperation().rawStoreOperationValue());
        targetSegment.set(m_unaligned_little_endian_float_layout, recordOffset + 16,
                attachment.clearRed());
        targetSegment.set(m_unaligned_little_endian_float_layout, recordOffset + 20,
                attachment.clearGreen());
        targetSegment.set(m_unaligned_little_endian_float_layout, recordOffset + 24,
                attachment.clearBlue());
        targetSegment.set(m_unaligned_little_endian_float_layout, recordOffset + 28,
                attachment.clearAlpha());
        return recordOffset + 32;
    }
}
