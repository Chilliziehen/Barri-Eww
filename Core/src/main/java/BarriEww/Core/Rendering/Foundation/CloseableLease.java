package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Implementations define their own guarantees in their field tables.
 * Execution-level CPU holder that releases exactly one reference when closed. It is not a
 * substitute for asset references or GPU completion tracking.
 */
public interface CloseableLease extends AutoCloseable {

    /**
     * @return boolean Whether this lease still holds its reference
     */
    boolean isOpen();

    /**
     * @note ThreadSafety: Defined by the implementation; closing twice must not release twice.
     * Releases this lease's reference. Never throws a checked exception.
     */
    @Override
    void close();
}
