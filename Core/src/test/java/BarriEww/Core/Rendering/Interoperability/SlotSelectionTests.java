package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Verifies the slot-selection value keeps its wire identities and value semantics.
 */
class SlotSelectionTests {

    @Test
    void selectionKeepsBothIdentitiesAndComparesByValue() {
        SlotSelection selection = new SlotSelection(11L, 21L);

        assertEquals(16L, SlotSelection.m_byte_size);
        assertEquals(11L, selection.getSelectionIdentifier());
        assertEquals(21L, selection.getPlanIdentifier());
        assertEquals(selection, new SlotSelection(11L, 21L));
        assertEquals(selection.hashCode(), new SlotSelection(11L, 21L).hashCode());
        assertFalse(selection.equals(new SlotSelection(12L, 21L)));
        assertFalse(selection.equals(new SlotSelection(11L, 22L)));
        assertFalse(selection.equals(null));
        assertFalse(selection.equals("not a selection"));
        assertEquals(selection, selection);
        assertTrue(selection.toString().contains("selectionIdentifier=11"));
    }

    @Test
    void selectionRejectsNonPositiveIdentities() {
        assertThrows(IllegalArgumentException.class, () -> new SlotSelection(0L, 21L));
        assertThrows(IllegalArgumentException.class, () -> new SlotSelection(11L, 0L));
        assertThrows(IllegalArgumentException.class, () -> new SlotSelection(-1L, 21L));
    }
}
