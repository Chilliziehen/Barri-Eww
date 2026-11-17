package BarriEww.Core.Rendering.Execution;

import BarriEww.Core.Rendering.Foundation.RenderingOperationException;

/**
 * @note ThreadSafety: Implementations are called on the coordination thread for one pass and must
 * not keep references beyond the call.
 * User or built-in drawer that filters, batches and writes tasks. It never issues driver commands
 * and never submits.
 */
public interface RenderDrawer {

    /**
     * @param DrawerContext drawerContext Borrowed context of this pass
     * @param RenderTaskBuilder taskBuilder Builder that publishes the tasks of this pass
     * @throws RenderingOperationException When the drawer cannot produce a valid task set
     */
    void buildTasks(DrawerContext drawerContext, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException;
}
