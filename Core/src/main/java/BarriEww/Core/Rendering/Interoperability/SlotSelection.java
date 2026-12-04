package BarriEww.Core.Rendering.Interoperability;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One pipeline or binding slot the frame's material sections were materialized for. It names the
 * selection (what was chosen) and the plan it belongs to, exactly as the wire record carries them.
 * The runtime resolves the plan by identity, never by table position: a pipeline slot names the
 * identifier of its pipeline record, a binding slot the identifier of its binding layout record.
 * Both identities are positive, so a positional reading could never address a table row.
 */
public final class SlotSelection {
    /** Byte size of one slot-selection record on the wire. */
    public static final long m_byte_size = 16L;

    private final long m_selection_identifier;
    private final long m_plan_identifier;

    /**
     * @param long selectionIdentifier Identity of the chosen selection; positive
     * @param long planIdentifier Identity of the pipeline record (pipeline slot) or binding layout
     *        record (binding slot) the slot binds; positive
     * @throws IllegalArgumentException When either identity is not positive
     */
    public SlotSelection(long selectionIdentifier, long planIdentifier) {
        if (selectionIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "selectionIdentifier must be positive: " + selectionIdentifier);
        }
        if (planIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "planIdentifier must be positive: " + planIdentifier);
        }
        m_selection_identifier = selectionIdentifier;
        m_plan_identifier = planIdentifier;
    }

    /**
     * @return long Identity of the chosen selection
     */
    public long getSelectionIdentifier() {
        return m_selection_identifier;
    }

    /**
     * @return long Identity of the plan the selection belongs to
     */
    public long getPlanIdentifier() {
        return m_plan_identifier;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SlotSelection otherSelection)) {
            return false;
        }
        return m_selection_identifier == otherSelection.m_selection_identifier
                && m_plan_identifier == otherSelection.m_plan_identifier;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_selection_identifier, m_plan_identifier);
    }

    @Override
    public String toString() {
        return "SlotSelection[" + "selectionIdentifier=" + m_selection_identifier + ", "
                + "planIdentifier=" + m_plan_identifier + "]";
    }
}
