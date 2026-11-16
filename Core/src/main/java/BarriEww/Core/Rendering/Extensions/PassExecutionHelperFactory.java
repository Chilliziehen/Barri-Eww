package BarriEww.Core.Rendering.Extensions;

import BarriEww.Core.Rendering.Foundation.RenderingOperationException;

/**
 * @note ThreadSafety: One factory instance is shared by the registry; each call creates a helper
 * owned exclusively by one execution.
 * Creates one helper per execution. A factory must not reuse mutable helper state across calls.
 */
public interface PassExecutionHelperFactory {

    /**
     * @note ThreadSafety: Called on the coordination thread while preparing an execution.
     * Creates a helper instance for one execution.
     *
     * @return PassExecutionHelper Fresh helper owned by the caller
     * @throws RenderingOperationException When the factory cannot create a helper
     */
    PassExecutionHelper createHelper() throws RenderingOperationException;
}
