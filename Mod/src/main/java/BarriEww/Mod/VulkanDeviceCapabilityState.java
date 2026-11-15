package BarriEww.Mod;

import java.util.concurrent.atomic.AtomicReference;

/**
 * @note ThreadSafety: Capability publication and owned clearing are atomic. Reads may occur concurrently
 * after device initialization and observe either the preceding complete state or the replacement.
 * Publishes the buffer-device-address negotiation result for exactly one logical Vulkan device.
 */
public final class VulkanDeviceCapabilityState {
    private static final DeviceCapability m_empty_device_capability =
        new DeviceCapability(0L, false);
    private static final AtomicReference<DeviceCapability> m_device_capability =
        new AtomicReference<>(m_empty_device_capability);

    /** Prevents utility-class instantiation. */
    private VulkanDeviceCapabilityState() {
    }

    /**
     * @note ThreadSafety: Concurrency-safe atomic publication. Minecraft device creation is expected
     * to invoke this once; a later publication completely replaces the earlier device state.
     * Publishes the negotiated capability for one successfully created logical Vulkan device.
     *
     * @param long logicalDeviceAddress Nonzero native address of the logical Vulkan device
     * @param boolean isBufferDeviceAddressEnabled Whether bufferDeviceAddress was negotiated
     */
    public static void publish(
        long logicalDeviceAddress,
        boolean isBufferDeviceAddressEnabled) {
        m_device_capability.set(new DeviceCapability(
            logicalDeviceAddress,
            isBufferDeviceAddressEnabled));
    }

    /**
     * @note ThreadSafety: Concurrency-safe volatile read of one immutable published value.
     * Reports success only when the supplied logical device is the published device and its
     * buffer-device-address feature was negotiated.
     *
     * @param long logicalDeviceAddress Native address of the logical Vulkan device being checked
     * @return boolean True only for the published device with successful feature negotiation
     */
    public static boolean isBufferDeviceAddressEnabled(long logicalDeviceAddress) {
        DeviceCapability deviceCapability = m_device_capability.get();
        return logicalDeviceAddress != 0L
            && deviceCapability.logicalDeviceAddress() == logicalDeviceAddress
            && deviceCapability.isBufferDeviceAddressEnabled();
    }

    /**
     * @note ThreadSafety: Concurrency-safe atomic compare-and-clear. A replacement publication cannot
     * be erased by an older device closing concurrently.
     * Clears capability state only when the supplied logical device currently owns publication.
     *
     * @param long logicalDeviceAddress Native address of the closing logical Vulkan device
     * @return boolean True when matching owned state was cleared; false for an absent or newer owner
     */
    public static boolean clearIfOwned(long logicalDeviceAddress) {
        while (true) {
            DeviceCapability deviceCapability = m_device_capability.get();
            if (logicalDeviceAddress == 0L
                || deviceCapability.logicalDeviceAddress() != logicalDeviceAddress) {
                return false;
            }
            if (m_device_capability.compareAndSet(
                deviceCapability,
                m_empty_device_capability)) {
                return true;
            }
        }
    }

    /** Immutable complete capability publication for one logical Vulkan device. */
    private static final class DeviceCapability {
        private final long m_logical_device_address;
        private final boolean m_is_buffer_device_address_enabled;

        public DeviceCapability(long logicalDeviceAddress, boolean isBufferDeviceAddressEnabled) {
            m_logical_device_address = logicalDeviceAddress;
            m_is_buffer_device_address_enabled = isBufferDeviceAddressEnabled;
        }

        public long logicalDeviceAddress() {
            return m_logical_device_address;
        }

        public boolean isBufferDeviceAddressEnabled() {
            return m_is_buffer_device_address_enabled;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof DeviceCapability otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_logical_device_address, otherValue.m_logical_device_address) && java.util.Objects.equals(m_is_buffer_device_address_enabled, otherValue.m_is_buffer_device_address_enabled);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_logical_device_address, m_is_buffer_device_address_enabled);
        }

        @Override
        public String toString() {
            return "DeviceCapability[" + "logicalDeviceAddress=" + m_logical_device_address + ", " + "isBufferDeviceAddressEnabled=" + m_is_buffer_device_address_enabled + "]";
        }
    }
}
