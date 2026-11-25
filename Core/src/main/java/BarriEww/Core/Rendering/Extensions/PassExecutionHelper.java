package BarriEww.Core.Rendering.Extensions;

import BarriEww.Core.Rendering.Execution.PreparePassContext;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.ResolvedPassContext;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;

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

    /**
     * @note ThreadSafety: Called on the coordination thread during Prepare, before freeze.
     * Fills the pass editor and may extend the resource request builder. A helper that does not
     * implement preparation reports it instead of silently producing an empty pass.
     *
     * @param PreparePassContext context Everything this pass may touch
     * @throws RenderingOperationException When preparation fails or is unsupported
     */
    default void prepare(PreparePassContext context) throws RenderingOperationException {
        throw unsupported("prepare");
    }

    /**
     * @note ThreadSafety: Called on the coordination thread during task building, after realize.
     * Appends the pass's tasks to the builder through the drawers it published during Prepare.
     * A helper that does not implement task building reports it instead of shipping an empty batch.
     *
     * @param ResolvedPassContext context Resolved plan, resources, scene and cancellation token
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @throws RenderingOperationException When task building fails or is unsupported
     */
    default void buildTasks(ResolvedPassContext context, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        throw unsupported("buildTasks");
    }

    private RenderingOperationException unsupported(String operationName) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.UNSUPPORTED_CAPABILITY, null, 0L, null, operationName,
                "helper " + getHelperTypeIdentifier()
                        + " does not implement " + operationName, null));
    }
}
