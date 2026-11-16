package BarriEww.Core.Rendering.Graph;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One pass of the figure definition. Its position in the definition list is the stable default
 * order; the name is diagnostic only and never an identity.
 */
public final class RenderPassNode {
    private final long m_pass_identifier;
    private final String m_name;
    private final RenderingDescription m_rendering_description;
    private final PassExecutionDomain m_execution_domain;
    private final PassSideEffect m_side_effect;

    /**
     * @param long passIdentifier Stable pass identity; positive
     * @param String name Non-blank diagnostic name
     * @param RenderingDescription renderingDescription Declared accesses, helper and attachments
     * @param PassExecutionDomain executionDomain Logical work kind
     * @param PassSideEffect sideEffect Whether the pass has effects outside the graph
     * @throws IllegalArgumentException When the identity is not positive or the name is blank
     */
    public RenderPassNode(long passIdentifier, String name,
                          RenderingDescription renderingDescription,
                          PassExecutionDomain executionDomain, PassSideEffect sideEffect) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException("passIdentifier must be positive: " + passIdentifier);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Pass name must not be blank");
        }
        m_pass_identifier = passIdentifier;
        m_name = name;
        m_rendering_description = Objects.requireNonNull(renderingDescription,
                "renderingDescription");
        m_execution_domain = Objects.requireNonNull(executionDomain, "executionDomain");
        m_side_effect = Objects.requireNonNull(sideEffect, "sideEffect");
    }

    /**
     * @return long Stable pass identity
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return String Diagnostic name
     */
    public String getName() {
        return m_name;
    }

    /**
     * @return RenderingDescription Declared accesses, helper and attachments
     */
    public RenderingDescription getRenderingDescription() {
        return m_rendering_description;
    }

    /**
     * @return PassExecutionDomain Logical work kind
     */
    public PassExecutionDomain getExecutionDomain() {
        return m_execution_domain;
    }

    /**
     * @return PassSideEffect Whether the pass has effects outside the graph
     */
    public PassSideEffect getSideEffect() {
        return m_side_effect;
    }

    @Override
    public String toString() {
        return "RenderPassNode[" + m_pass_identifier + " " + m_name + ", " + m_execution_domain
                + ", " + m_side_effect + "]";
    }
}
