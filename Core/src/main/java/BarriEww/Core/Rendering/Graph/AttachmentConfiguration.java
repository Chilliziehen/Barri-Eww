package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceKind;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One attachment slot of a rendering scope: the referenced leaf, its load/store contract, clear
 * values and the write coverage a drawer guarantees.
 */
public final class AttachmentConfiguration {
    private static final int m_depth_stencil_slot = -1;
    private static final int m_color_clear_value_count = 4;
    private static final int m_depth_stencil_clear_value_count = 2;

    private final int m_color_attachment_slot;
    private final ResourceReference m_resource_reference;
    private final AttachmentLoadPolicy m_load_policy;
    private final ResourceStorePolicy m_store_policy;
    private final double[] m_clear_values;
    private final WriteCoverage m_draw_write_coverage;
    private final boolean m_is_read_only;

    /**
     * @param int colorAttachmentSlot Color slot in [0, n) or -1 for depth/stencil
     * @param ResourceReference resourceReference Single leaf reference, never a collection
     * @param AttachmentLoadPolicy loadPolicy Load, clear or discard behaviour on entry
     * @param ResourceStorePolicy storePolicy Whether results stay readable
     * @param double[] clearValues Four color values, two depth/stencil values, or empty
     * @param WriteCoverage drawWriteCoverage Coverage the drawer guarantees
     * @param boolean isReadOnly Whether the attachment is read-only depth/stencil
     * @throws IllegalArgumentException When a field is outside its domain or the combination is
     *         contradictory
     */
    public AttachmentConfiguration(int colorAttachmentSlot,
                                   ResourceReference resourceReference,
                                   AttachmentLoadPolicy loadPolicy,
                                   ResourceStorePolicy storePolicy, double[] clearValues,
                                   WriteCoverage drawWriteCoverage, boolean isReadOnly) {
        Objects.requireNonNull(resourceReference, "resourceReference");
        if (resourceReference.getReferenceKind() != ResourceReferenceKind.LEAF) {
            throw new IllegalArgumentException(
                    "Attachment slots address one leaf; collections are not implicit MRT");
        }
        if (colorAttachmentSlot < m_depth_stencil_slot) {
            throw new IllegalArgumentException(
                    "colorAttachmentSlot must be -1 or non-negative");
        }
        boolean isDepthStencilSlot = colorAttachmentSlot == m_depth_stencil_slot;
        if (isReadOnly && !isDepthStencilSlot) {
            throw new IllegalArgumentException("Only depth/stencil attachments may be read-only");
        }
        if (resourceReference.getResourceHandle().getResourceKind() != ResourceKind.IMAGE) {
            throw new IllegalArgumentException("Attachment slots address image leaves only");
        }
        double[] copiedClearValues = Objects.requireNonNull(clearValues, "clearValues").clone();
        if (copiedClearValues.length != 0
                && copiedClearValues.length != m_color_clear_value_count
                && copiedClearValues.length != m_depth_stencil_clear_value_count) {
            throw new IllegalArgumentException("Clear values must be empty, 4 color or 2"
                    + " depth/stencil values but were " + copiedClearValues.length);
        }
        if (!isDepthStencilSlot && copiedClearValues.length
                == m_depth_stencil_clear_value_count) {
            throw new IllegalArgumentException(
                    "Color attachments need four clear values, not two");
        }
        for (double clearValue : copiedClearValues) {
            if (!Double.isFinite(clearValue)) {
                throw new IllegalArgumentException("Clear values must be finite");
            }
        }
        if (isDepthStencilSlot && copiedClearValues.length == m_depth_stencil_clear_value_count
                && (copiedClearValues[0] < 0.0 || copiedClearValues[0] > 1.0)) {
            throw new IllegalArgumentException("Depth clear value must lie in [0, 1]");
        }
        if (isReadOnly) {
            if (loadPolicy != AttachmentLoadPolicy.LOAD
                    || storePolicy != ResourceStorePolicy.STORE
                    || copiedClearValues.length != 0
                    || drawWriteCoverage != WriteCoverage.NO_DEFINED_CONTENT) {
                throw new IllegalArgumentException(
                        "Read-only depth/stencil needs LOAD, STORE, no clear and no coverage");
            }
        }
        if (loadPolicy == AttachmentLoadPolicy.CLEAR && copiedClearValues.length == 0) {
            throw new IllegalArgumentException("A clear load policy needs clear values");
        }
        m_color_attachment_slot = colorAttachmentSlot;
        m_resource_reference = resourceReference;
        m_load_policy = Objects.requireNonNull(loadPolicy, "loadPolicy");
        m_store_policy = Objects.requireNonNull(storePolicy, "storePolicy");
        m_clear_values = copiedClearValues;
        m_draw_write_coverage = Objects.requireNonNull(drawWriteCoverage, "drawWriteCoverage");
        m_is_read_only = isReadOnly;
    }

    /**
     * @return int Color slot or -1 for depth/stencil
     */
    public int getColorAttachmentSlot() {
        return m_color_attachment_slot;
    }

    /**
     * @return ResourceReference Referenced leaf
     */
    public ResourceReference getResourceReference() {
        return m_resource_reference;
    }

    /**
     * @return AttachmentLoadPolicy Load behaviour on entry
     */
    public AttachmentLoadPolicy getLoadPolicy() {
        return m_load_policy;
    }

    /**
     * @return ResourceStorePolicy Store behaviour on exit
     */
    public ResourceStorePolicy getStorePolicy() {
        return m_store_policy;
    }

    /**
     * @return double[] Defensive copy of the clear values
     */
    public double[] getClearValues() {
        return m_clear_values.clone();
    }

    /**
     * @return WriteCoverage Coverage guaranteed by the drawer
     */
    public WriteCoverage getDrawWriteCoverage() {
        return m_draw_write_coverage;
    }

    /**
     * @return boolean Whether this is a read-only depth/stencil attachment
     */
    public boolean isReadOnly() {
        return m_is_read_only;
    }

    /**
     * @return boolean Whether this slot is the depth/stencil slot
     */
    public boolean isDepthStencilSlot() {
        return m_color_attachment_slot == m_depth_stencil_slot;
    }
}
