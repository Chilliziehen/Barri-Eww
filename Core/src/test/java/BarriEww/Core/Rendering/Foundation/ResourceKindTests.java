package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Unit tests for the explicit resource-kind protocol mapping. */
class ResourceKindTests {

    @Test
    void protocolCodesAreExplicitlyAssigned() {
        assertEquals(1, ResourceKind.IMAGE.getProtocolCode());
        assertEquals(2, ResourceKind.BUFFER.getProtocolCode());
        assertEquals(3, ResourceKind.MATERIAL.getProtocolCode());
        assertEquals(4, ResourceKind.MESH.getProtocolCode());
    }

    @Test
    void protocolCodesRoundTrip() {
        for (ResourceKind resourceKind : ResourceKind.values()) {
            assertEquals(resourceKind,
                    ResourceKind.fromProtocolCode(resourceKind.getProtocolCode()));
        }
    }

    @Test
    void unknownProtocolCodesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ResourceKind.fromProtocolCode(0));
        assertThrows(IllegalArgumentException.class, () -> ResourceKind.fromProtocolCode(5));
        assertThrows(IllegalArgumentException.class, () -> ResourceKind.fromProtocolCode(-1));
    }
}
