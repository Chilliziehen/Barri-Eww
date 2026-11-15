package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for enabled-device capabilities and their requirement checks. */
class DeviceCapabilitiesTests {

    private static Map<Integer, FormatCapabilities> createFormatTable() {
        Map<Integer, FormatCapabilities> formatTable = new HashMap<>();
        formatTable.put(7, new FormatCapabilities(7, 0b11L, 0b10, true, false));
        return formatTable;
    }

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L,
                true, true, true, false, false, false, createFormatTable());
    }

    @Test
    void accessorsExposeTheEnabledSnapshot() {
        DeviceCapabilities capabilities = createCapabilities();

        assertEquals(1L, capabilities.getDeviceGeneration());
        assertEquals(0, capabilities.getGraphicsQueueIdentifier());
        assertEquals(0b111L, capabilities.getGraphicsQueueOperationBits());
        assertEquals(8192, capabilities.getMaximumImageDimension());
        assertEquals(8, capabilities.getMaximumColorAttachmentCount());
        assertEquals(1073741824L, capabilities.getMaximumStorageBufferRange());
        assertEquals(256L, capabilities.getUniformBufferOffsetAlignment());
        assertEquals(16L, capabilities.getStorageBufferOffsetAlignment());
        assertTrue(capabilities.isDynamicRenderingEnabled());
        assertTrue(capabilities.isSynchronizationTwoEnabled());
        assertTrue(capabilities.isBufferDeviceAddressEnabled());
        assertFalse(capabilities.isDescriptorIndexingEnabled());
        assertFalse(capabilities.isTimelineSemaphoreEnabled());
        assertFalse(capabilities.isRayTracingEnabled());
        assertSame(capabilities.getFormatCapabilities().get(7),
                capabilities.getFormatCapabilities().get(7));
    }

    @Test
    void formatTableIsDefensivelyCopied() {
        Map<Integer, FormatCapabilities> formatTable = createFormatTable();
        DeviceCapabilities capabilities = new DeviceCapabilities(1L, 0, 1L, 1024, 1, 1024L,
                256L, 16L, true, false, false, false, false, false, formatTable);

        formatTable.clear();
        assertTrue(capabilities.getFormatCapabilities().containsKey(7));
        assertThrows(UnsupportedOperationException.class,
                () -> capabilities.getFormatCapabilities().put(9,
                        new FormatCapabilities(9, 1L, 1, false, false)));
    }

    @Test
    void unknownFormatIsRejectedWithStructuredFailure() {
        DeviceCapabilities capabilities = createCapabilities();

        RenderingOperationException exception = assertThrows(RenderingOperationException.class,
                () -> capabilities.requireFormat(99));
        assertEquals(RenderingErrorCode.UNSUPPORTED_CAPABILITY,
                exception.getFailure().getErrorCode());
    }

    @Test
    void queueOperationsAndGenerationAreChecked() throws RenderingOperationException {
        DeviceCapabilities capabilities = createCapabilities();

        capabilities.requireQueueOperations(0b001L);
        capabilities.requireSameDevice(1L);
        assertThrows(RenderingOperationException.class,
                () -> capabilities.requireQueueOperations(0b1000L));
        assertThrows(RenderingOperationException.class,
                () -> capabilities.requireSameDevice(2L));
    }

    @Test
    void invalidNumericFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(0L, 0, 1L, 1024, 1, 1024L, 256L, 16L,
                        true, false, false, false, false, false, createFormatTable()));
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 1024, 1, 1024L, 255L, 16L,
                        true, false, false, false, false, false, createFormatTable()));
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 1024, 1, 1024L, 256L, 0L,
                        true, false, false, false, false, false, createFormatTable()));
        assertThrows(IllegalArgumentException.class,
                () -> new DeviceCapabilities(1L, 0, 1L, 0, 1, 1024L, 256L, 16L,
                        true, false, false, false, false, false, createFormatTable()));
    }
}
