package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for logical resource identity. */
class ResourceHandleTests {

    @Test
    void sameSlotFromDifferentRegistriesNeverComparesEqual() {
        ResourceHandle first = new ResourceHandle(1L, 3, 7L, ResourceKind.IMAGE);
        ResourceHandle second = new ResourceHandle(2L, 3, 7L, ResourceKind.IMAGE);

        assertNotEquals(first, second);
    }

    @Test
    void generationParticipatesInIdentity() {
        ResourceHandle first = new ResourceHandle(1L, 0, 1L, ResourceKind.BUFFER);
        ResourceHandle second = new ResourceHandle(1L, 0, 2L, ResourceKind.BUFFER);

        assertNotEquals(first, second);
    }

    @Test
    void kindParticipatesInIdentity() {
        ResourceHandle image = new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);
        ResourceHandle buffer = new ResourceHandle(1L, 0, 1L, ResourceKind.BUFFER);

        assertNotEquals(image, buffer);
    }

    @Test
    void equalValueObjectsShareHashCode() {
        ResourceHandle first = new ResourceHandle(9L, 4, 11L, ResourceKind.MESH);
        ResourceHandle second = new ResourceHandle(9L, 4, 11L, ResourceKind.MESH);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void invalidScalarFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResourceHandle(0L, 0, 1L, ResourceKind.IMAGE));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourceHandle(1L, -1, 1L, ResourceKind.IMAGE));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourceHandle(1L, 0, 0L, ResourceKind.IMAGE));
        assertThrows(NullPointerException.class,
                () -> new ResourceHandle(1L, 0, 1L, null));
    }

    @Test
    void diagnosticTextCarriesAllIdentityFields() {
        ResourceHandle handle = new ResourceHandle(5L, 2, 8L, ResourceKind.IMAGE);
        String text = handle.toString();

        assertTrue(text.contains("registry=5"));
        assertTrue(text.contains("slot=2"));
        assertTrue(text.contains("generation=8"));
        assertTrue(text.contains("IMAGE"));
    }
}
