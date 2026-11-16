package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete attachment set of one rendering scope: contiguous color slots, an optional
 * depth/stencil slot and the rendered area.
 */
public final class PassAttachmentConfiguration {
    private final List<AttachmentConfiguration> m_color_attachments;
    private final AttachmentConfiguration m_depth_stencil_attachment;
    private final RenderArea m_render_area;

    /**
     * @param List<AttachmentConfiguration> colorAttachments Color attachments in slot order
     * @param AttachmentConfiguration depthStencilAttachment Depth/stencil slot, or null
     * @param RenderArea renderArea Rendered rectangle, or null when there are no attachments
     * @throws IllegalArgumentException When slots are not contiguous or an attachment is invalid
     */
    public PassAttachmentConfiguration(List<AttachmentConfiguration> colorAttachments,
                                       AttachmentConfiguration depthStencilAttachment,
                                       RenderArea renderArea) {
        List<AttachmentConfiguration> copiedAttachments = List.copyOf(
                Objects.requireNonNull(colorAttachments, "colorAttachments"));
        List<AttachmentConfiguration> sortedAttachments = new ArrayList<>(copiedAttachments);
        sortedAttachments.sort(java.util.Comparator.comparingInt(
                AttachmentConfiguration::getColorAttachmentSlot));
        for (int slotIndex = 0; slotIndex < sortedAttachments.size(); slotIndex++) {
            if (sortedAttachments.get(slotIndex).getColorAttachmentSlot() != slotIndex) {
                throw new IllegalArgumentException(
                        "Color attachment slots must be contiguous from zero");
            }
        }
        if (depthStencilAttachment != null && !depthStencilAttachment.isDepthStencilSlot()) {
            throw new IllegalArgumentException(
                    "Depth/stencil attachment must use slot -1");
        }
        boolean hasAttachments = !copiedAttachments.isEmpty() || depthStencilAttachment != null;
        if (!hasAttachments && renderArea != null) {
            throw new IllegalArgumentException("A scope without attachments has no render area");
        }
        if (hasAttachments && renderArea == null) {
            throw new IllegalArgumentException("A scope with attachments needs a render area");
        }
        m_color_attachments = List.copyOf(sortedAttachments);
        m_depth_stencil_attachment = depthStencilAttachment;
        m_render_area = renderArea;
    }

    /**
     * @return List<AttachmentConfiguration> Immutable color attachments in slot order
     */
    public List<AttachmentConfiguration> getColorAttachments() {
        return m_color_attachments;
    }

    /**
     * @return Optional<AttachmentConfiguration> Depth/stencil attachment, if any
     */
    public Optional<AttachmentConfiguration> getDepthStencilAttachment() {
        return Optional.ofNullable(m_depth_stencil_attachment);
    }

    /**
     * @return Optional<RenderArea> Rendered rectangle, if any
     */
    public Optional<RenderArea> getRenderArea() {
        return Optional.ofNullable(m_render_area);
    }

    /**
     * @return boolean Whether this scope has at least one attachment
     */
    public boolean hasAttachments() {
        return !m_color_attachments.isEmpty() || m_depth_stencil_attachment != null;
    }

    /**
     * @return boolean Whether every attachment declares the same usage family order
     */
    public boolean hasOnlyAttachmentUsage() {
        for (AttachmentConfiguration attachment : m_color_attachments) {
            ResourceUsage declaredUsage = attachment.isReadOnly()
                    ? ResourceUsage.SAMPLED : ResourceUsage.COLOR_ATTACHMENT;
            if (declaredUsage != ResourceUsage.COLOR_ATTACHMENT) {
                return false;
            }
        }
        return true;
    }
}
