package BarriEww.Core.Interoperability;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * The Java-owned Vulkan bootstrap handles (encoded as their native pointer values) that a
 * Native presentation runtime borrows (ADR-0004). Java retains ownership and must keep every
 * handle valid until the runtime is closed.
 * @warning MemoryOwnership: Java owns and destroys these Vulkan objects; Native only borrows
 * them for the runtime's lifetime and destroys none of them.
 */
public final class PresentationBootstrapHandles {
    private final long m_instance_handle;
    private final long m_physical_device_handle;
    private final long m_logical_device_handle;
    private final long m_surface_handle;
    private final long m_graphics_queue_handle;
    private final long m_present_queue_handle;
    private final int m_graphics_queue_family_index;
    private final int m_present_queue_family_index;

    public PresentationBootstrapHandles(long instanceHandle, long physicalDeviceHandle, long logicalDeviceHandle, long surfaceHandle, long graphicsQueueHandle, long presentQueueHandle, int graphicsQueueFamilyIndex, int presentQueueFamilyIndex) {
        m_instance_handle = instanceHandle;
        m_physical_device_handle = physicalDeviceHandle;
        m_logical_device_handle = logicalDeviceHandle;
        m_surface_handle = surfaceHandle;
        m_graphics_queue_handle = graphicsQueueHandle;
        m_present_queue_handle = presentQueueHandle;
        m_graphics_queue_family_index = graphicsQueueFamilyIndex;
        m_present_queue_family_index = presentQueueFamilyIndex;
    }

    public long instanceHandle() {
        return m_instance_handle;
    }

    public long physicalDeviceHandle() {
        return m_physical_device_handle;
    }

    public long logicalDeviceHandle() {
        return m_logical_device_handle;
    }

    public long surfaceHandle() {
        return m_surface_handle;
    }

    public long graphicsQueueHandle() {
        return m_graphics_queue_handle;
    }

    public long presentQueueHandle() {
        return m_present_queue_handle;
    }

    public int graphicsQueueFamilyIndex() {
        return m_graphics_queue_family_index;
    }

    public int presentQueueFamilyIndex() {
        return m_present_queue_family_index;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PresentationBootstrapHandles otherValue)) {
            return false;
        }
        return java.util.Objects.equals(m_instance_handle, otherValue.m_instance_handle) && java.util.Objects.equals(m_physical_device_handle, otherValue.m_physical_device_handle) && java.util.Objects.equals(m_logical_device_handle, otherValue.m_logical_device_handle) && java.util.Objects.equals(m_surface_handle, otherValue.m_surface_handle) && java.util.Objects.equals(m_graphics_queue_handle, otherValue.m_graphics_queue_handle) && java.util.Objects.equals(m_present_queue_handle, otherValue.m_present_queue_handle) && java.util.Objects.equals(m_graphics_queue_family_index, otherValue.m_graphics_queue_family_index) && java.util.Objects.equals(m_present_queue_family_index, otherValue.m_present_queue_family_index);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(m_instance_handle, m_physical_device_handle, m_logical_device_handle, m_surface_handle, m_graphics_queue_handle, m_present_queue_handle, m_graphics_queue_family_index, m_present_queue_family_index);
    }

    @Override
    public String toString() {
        return "PresentationBootstrapHandles[" + "instanceHandle=" + m_instance_handle + ", " + "physicalDeviceHandle=" + m_physical_device_handle + ", " + "logicalDeviceHandle=" + m_logical_device_handle + ", " + "surfaceHandle=" + m_surface_handle + ", " + "graphicsQueueHandle=" + m_graphics_queue_handle + ", " + "presentQueueHandle=" + m_present_queue_handle + ", " + "graphicsQueueFamilyIndex=" + m_graphics_queue_family_index + ", " + "presentQueueFamilyIndex=" + m_present_queue_family_index + "]";
    }
}
