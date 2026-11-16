package BarriEww.Core.Rendering.Extensions;

/**
 * @note ThreadSafety: One instance belongs to one execution and one graph pass; it is created by
 * its factory on the coordination thread and must not be shared between executions.
 * Trusted helper that prepares one pass and later builds its tasks. Preparation and task building
 * are added by the frame-orchestration card, once {@code PreparedPass}, {@code ResolvedPassContext}
 * and {@code RenderTaskBuilder} exist; this type currently fixes the identity and configuration
 * contract that the registry can already enforce.
 */
public interface PassExecutionHelper {

    /**
     * @return String Stable reverse-domain helper type identifier
     */
    String getHelperTypeIdentifier();

    /**
     * @return long Implementation revision of this helper
     */
    long getImplementationRevision();

    /**
     * @note ThreadSafety: Called on the coordination thread during Prepare.
     * Verifies that a prepared drawer configuration belongs to this helper revision.
     *
     * @param PreparedDrawerConfiguration configuration Configuration produced earlier in Prepare
     * @throws IllegalStateException When the configuration belongs to another revision or is
     *         incomplete
     */
    void validatePreparedConfiguration(PreparedDrawerConfiguration configuration);
}
