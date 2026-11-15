package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for explicit access-mode protocol values. */
class AccessModeTests {

    @Test
    void protocolCodesRoundTrip() {
        for (AccessMode accessMode : AccessMode.values()) {
            assertEquals(accessMode, AccessMode.fromProtocolCode(accessMode.getProtocolCode()));
        }
    }

    @Test
    void readAndWriteInclusionFollowsTheMode() {
        assertTrue(AccessMode.READ.includesRead());
        assertFalse(AccessMode.READ.includesWrite());
        assertFalse(AccessMode.WRITE.includesRead());
        assertTrue(AccessMode.WRITE.includesWrite());
        assertTrue(AccessMode.READ_WRITE.includesRead());
        assertTrue(AccessMode.READ_WRITE.includesWrite());
    }

    @Test
    void unknownCodesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> AccessMode.fromProtocolCode(0));
        assertThrows(IllegalArgumentException.class, () -> AccessMode.fromProtocolCode(4));
    }
}
