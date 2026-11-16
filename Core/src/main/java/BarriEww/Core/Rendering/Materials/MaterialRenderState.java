package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Rendering state of one material. The CPU classification drives selection and sorting only; the
 * actual shader, blend and depth differences live in the pipeline description.
 */
public final class MaterialRenderState {
    private final MaterialClassification m_classification;
    private final boolean m_depth_test_enabled;
    private final boolean m_depth_write_enabled;
    private final CommandStreamCompareOperation m_depth_comparison;
    private final CommandStreamCullMode m_cull_mode;
    private final CommandStreamFrontFace m_front_face;

    /**
     * @param MaterialClassification classification Scene classification of the material
     * @param boolean depthTestEnabled Whether depth testing is enabled
     * @param boolean depthWriteEnabled Whether depth writes are enabled
     * @param CommandStreamCompareOperation depthComparison Depth comparison operation
     * @param CommandStreamCullMode cullMode Rasterization cull mode
     * @param CommandStreamFrontFace frontFace Front-face winding order
     */
    public MaterialRenderState(MaterialClassification classification, boolean depthTestEnabled,
                               boolean depthWriteEnabled,
                               CommandStreamCompareOperation depthComparison,
                               CommandStreamCullMode cullMode, CommandStreamFrontFace frontFace) {
        m_classification = Objects.requireNonNull(classification, "classification");
        m_depth_test_enabled = depthTestEnabled;
        m_depth_write_enabled = depthWriteEnabled;
        m_depth_comparison = Objects.requireNonNull(depthComparison, "depthComparison");
        m_cull_mode = Objects.requireNonNull(cullMode, "cullMode");
        m_front_face = Objects.requireNonNull(frontFace, "frontFace");
    }

    /**
     * @return MaterialClassification Scene classification
     */
    public MaterialClassification getClassification() {
        return m_classification;
    }

    /**
     * @return boolean Whether depth testing is enabled
     */
    public boolean isDepthTestEnabled() {
        return m_depth_test_enabled;
    }

    /**
     * @return boolean Whether depth writes are enabled
     */
    public boolean isDepthWriteEnabled() {
        return m_depth_write_enabled;
    }

    /**
     * @return CommandStreamCompareOperation Depth comparison operation
     */
    public CommandStreamCompareOperation getDepthComparison() {
        return m_depth_comparison;
    }

    /**
     * @return CommandStreamCullMode Rasterization cull mode
     */
    public CommandStreamCullMode getCullMode() {
        return m_cull_mode;
    }

    /**
     * @return CommandStreamFrontFace Front-face winding order
     */
    public CommandStreamFrontFace getFrontFace() {
        return m_front_face;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MaterialRenderState otherState)) {
            return false;
        }
        return m_classification == otherState.m_classification
                && m_depth_test_enabled == otherState.m_depth_test_enabled
                && m_depth_write_enabled == otherState.m_depth_write_enabled
                && m_depth_comparison == otherState.m_depth_comparison
                && m_cull_mode == otherState.m_cull_mode
                && m_front_face == otherState.m_front_face;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_classification, m_depth_test_enabled, m_depth_write_enabled,
                m_depth_comparison, m_cull_mode, m_front_face);
    }

    @Override
    public String toString() {
        return "MaterialRenderState[" + m_classification + ", depthTest=" + m_depth_test_enabled
                + ", depthWrite=" + m_depth_write_enabled + "]";
    }
}
