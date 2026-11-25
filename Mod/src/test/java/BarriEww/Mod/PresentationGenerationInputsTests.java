package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: Immutable values only; no shared state.
 * Verifies the readiness gate the presentation coordinator relies on and the capability publication
 * the device mixin clears.
 */
final class PresentationGenerationInputsTests {
    private static final PresentationBootstrapHandles m_handles =
        new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);

    @Test
    void inputsAreReadyOnlyWithHandlesAndHostColor() {
        PresentationGenerationInputs ready = new PresentationGenerationInputs(m_handles, 1280, 720,
            true, true);
        assertTrue(ready.isReady());
        assertTrue(ready.isNativeLibraryReady());
        assertTrue(ready.isHostColorTextureReady());
        assertEquals(1280, ready.framebufferWidth());
        assertEquals(720, ready.framebufferHeight());

        assertFalse(new PresentationGenerationInputs(m_handles, 1280, 720, false, true)
            .isReady());
        assertFalse(new PresentationGenerationInputs(m_handles, 1280, 720, true, false)
            .isReady());
        assertFalse(new PresentationGenerationInputs(null, 1280, 720, true, true).isReady());
    }

    @Test
    void inputsCompareByValue() {
        PresentationGenerationInputs first = new PresentationGenerationInputs(m_handles, 1280, 720,
            true, true);
        PresentationGenerationInputs same = new PresentationGenerationInputs(m_handles, 1280, 720,
            true, true);
        PresentationGenerationInputs other = new PresentationGenerationInputs(m_handles, 640, 480,
            true, true);

        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, other);
        assertTrue(first.toString().contains("1280"));
    }

    @Test
    void capabilityPublicationOnlyAppliesToItsOwner() {
        VulkanDeviceCapabilityState.publish(0x1234L, true);
        assertTrue(VulkanDeviceCapabilityState.isBufferDeviceAddressEnabled(0x1234L));
        assertFalse(VulkanDeviceCapabilityState.isBufferDeviceAddressEnabled(0x9999L));

        assertTrue(VulkanDeviceCapabilityState.clearIfOwned(0x1234L));
        assertFalse(VulkanDeviceCapabilityState.clearIfOwned(0x1234L));
        assertFalse(VulkanDeviceCapabilityState.isBufferDeviceAddressEnabled(0x1234L));
    }
}
