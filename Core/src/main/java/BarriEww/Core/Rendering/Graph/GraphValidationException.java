package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;

/**
 * @note ThreadSafety: Immutable failure carrier; safe to hand to the coordinator.
 * Graph-specific validation failure. It adds no field: the structured failure already carries the
 * execution, pass, resource and range context.
 */
public final class GraphValidationException extends RenderingOperationException {
    private static final long m_serial_version_identifier = 1L;

    /**
     * @param RenderingFailure failure Structured graph failure
     */
    public GraphValidationException(RenderingFailure failure) {
        super(failure);
    }
}
