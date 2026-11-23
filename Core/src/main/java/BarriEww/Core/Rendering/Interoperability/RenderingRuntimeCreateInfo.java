package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish into one create request.
 * Bootstrap and capacity parameters of one rendering runtime. Borrowed device handles appear only
 * here; they never become logical resource handles, and a zero present queue or surface means the
 * runtime is headless.
 */
public final class RenderingRuntimeCreateInfo {
    /** Capability bit of dynamic rendering. */
    public static final long m_capability_dynamic_rendering = 1L;
    /** Capability bit of synchronization two. */
    public static final long m_capability_synchronization_two = 2L;
    /** Capability bit of buffer device address. */
    public static final long m_capability_buffer_device_address = 4L;
    /** Capability bit of descriptor indexing. */
    public static final long m_capability_descriptor_indexing = 8L;
    /** Capability bit of timeline semaphores. */
    public static final long m_capability_timeline_semaphore = 16L;
    /** Capability bit of ray tracing. */
    public static final long m_capability_ray_tracing = 32L;
    /** Capability bit declaring the dynamic rendering extension entry point is enabled. */
    public static final long m_capability_dynamic_rendering_extension = 64L;

    private static final long m_defined_capability_bits = m_capability_dynamic_rendering
            | m_capability_synchronization_two | m_capability_buffer_device_address
            | m_capability_descriptor_indexing | m_capability_timeline_semaphore
            | m_capability_ray_tracing | m_capability_dynamic_rendering_extension;

    private final long m_instance_handle;
    private final long m_physical_device_handle;
    private final long m_logical_device_handle;
    private final long m_graphics_queue_handle;
    private final long m_present_queue_handle;
    private final long m_surface_handle;
    private final long m_device_generation;
    private final long m_host_owner_generation;
    private final int m_graphics_queue_family;
    private final int m_present_queue_family;
    private final int m_worker_count;
    private final int m_queue_capacity;
    private final int m_maximum_frames_in_flight;
    private final int m_enabled_application_programming_interface_version;
    private final long m_maximum_tasks_per_execution;
    private final long m_maximum_input_bytes;
    private final long m_maximum_resource_count;
    private final long m_enabled_capability_mask;
    private final long m_shutdown_timeout_nanoseconds;
    private final long m_maximum_receipt_count;
    private final long m_maximum_descriptor_count;
    private final long m_maximum_barrier_count;

    /**
     * @param long instanceHandle Borrowed instance handle; non-zero
     * @param long physicalDeviceHandle Borrowed physical device handle; non-zero
     * @param long logicalDeviceHandle Borrowed logical device handle; non-zero
     * @param long graphicsQueueHandle Borrowed graphics queue handle; non-zero
     * @param long presentQueueHandle Borrowed present queue handle, or zero for headless
     * @param long surfaceHandle Borrowed surface handle, or zero for headless
     * @param long deviceGeneration Device generation of these handles; positive
     * @param long hostOwnerGeneration Host owner generation; positive
     * @param int graphicsQueueFamily Graphics queue family index; non-negative
     * @param int presentQueueFamily Present queue family index; non-negative
     * @param int workerCount Native worker count; positive
     * @param int queueCapacity Pending work capacity; positive
     * @param int maximumFramesInFlight Frames in flight; positive
     * @param int enabledApplicationProgrammingInterfaceVersion Enabled API version; positive
     * @param long maximumTasksPerExecution Task budget per execution; positive
     * @param long maximumInputBytes Input byte budget; positive
     * @param long maximumResourceCount Resource budget; positive
     * @param long enabledCapabilityMask Enabled device capability bits
     * @param long shutdownTimeoutNanoseconds Shutdown budget; positive
     * @param long maximumReceiptCount Native receipt budget; positive
     * @param long maximumDescriptorCount Native descriptor budget; positive
     * @param long maximumBarrierCount Native barrier budget; positive
     * @throws IllegalArgumentException When a handle, generation or budget is outside its domain
     */
    public RenderingRuntimeCreateInfo(long instanceHandle, long physicalDeviceHandle,
                                      long logicalDeviceHandle, long graphicsQueueHandle,
                                      long presentQueueHandle, long surfaceHandle,
                                      long deviceGeneration, long hostOwnerGeneration,
                                      int graphicsQueueFamily, int presentQueueFamily,
                                      int workerCount, int queueCapacity,
                                      int maximumFramesInFlight,
                                      int enabledApplicationProgrammingInterfaceVersion,
                                      long maximumTasksPerExecution, long maximumInputBytes,
                                      long maximumResourceCount, long enabledCapabilityMask,
                                      long shutdownTimeoutNanoseconds,
                                      long maximumReceiptCount, long maximumDescriptorCount,
                                      long maximumBarrierCount) {
        if (instanceHandle == 0L || physicalDeviceHandle == 0L || logicalDeviceHandle == 0L
                || graphicsQueueHandle == 0L) {
            throw new IllegalArgumentException(
                    "Instance, device and graphics queue handles must be non-zero");
        }
        if ((presentQueueHandle == 0L) != (surfaceHandle == 0L)) {
            throw new IllegalArgumentException(
                    "Present queue and surface must both be set or both be absent");
        }
        if (deviceGeneration <= 0L || hostOwnerGeneration <= 0L) {
            throw new IllegalArgumentException(
                    "Device and host owner generations must be positive");
        }
        if (graphicsQueueFamily < 0 || presentQueueFamily < 0) {
            throw new IllegalArgumentException("Queue families must not be negative");
        }
        if (workerCount <= 0 || queueCapacity <= 0 || maximumFramesInFlight <= 0
                || enabledApplicationProgrammingInterfaceVersion <= 0) {
            throw new IllegalArgumentException(
                    "Worker, queue, frame and API version values must be positive");
        }
        if (maximumTasksPerExecution <= 0L || maximumInputBytes <= 0L
                || maximumResourceCount <= 0L || shutdownTimeoutNanoseconds <= 0L) {
            throw new IllegalArgumentException("Every runtime budget must be positive");
        }
        if (maximumReceiptCount <= 0L || maximumDescriptorCount <= 0L
                || maximumBarrierCount <= 0L) {
            throw new IllegalArgumentException("Native capacity budgets must be positive");
        }
        if ((enabledCapabilityMask & ~m_defined_capability_bits) != 0L) {
            throw new IllegalArgumentException(
                    "Unknown capability bits: " + enabledCapabilityMask);
        }
        m_instance_handle = instanceHandle;
        m_physical_device_handle = physicalDeviceHandle;
        m_logical_device_handle = logicalDeviceHandle;
        m_graphics_queue_handle = graphicsQueueHandle;
        m_present_queue_handle = presentQueueHandle;
        m_surface_handle = surfaceHandle;
        m_device_generation = deviceGeneration;
        m_host_owner_generation = hostOwnerGeneration;
        m_graphics_queue_family = graphicsQueueFamily;
        m_present_queue_family = presentQueueFamily;
        m_worker_count = workerCount;
        m_queue_capacity = queueCapacity;
        m_maximum_frames_in_flight = maximumFramesInFlight;
        m_enabled_application_programming_interface_version =
                enabledApplicationProgrammingInterfaceVersion;
        m_maximum_tasks_per_execution = maximumTasksPerExecution;
        m_maximum_input_bytes = maximumInputBytes;
        m_maximum_resource_count = maximumResourceCount;
        m_enabled_capability_mask = enabledCapabilityMask;
        m_shutdown_timeout_nanoseconds = shutdownTimeoutNanoseconds;
        m_maximum_receipt_count = maximumReceiptCount;
        m_maximum_descriptor_count = maximumDescriptorCount;
        m_maximum_barrier_count = maximumBarrierCount;
    }

    /**
     * @return boolean Whether the runtime is headless
     */
    public boolean isHeadless() {
        return m_surface_handle == 0L;
    }

    /**
     * @param RenderingLimits limits Foundation limits of the same runtime
     * @return boolean Whether the duplicated task, resource and in-flight budgets agree
     */
    public boolean isConsistentWith(RenderingLimits limits) {
        Objects.requireNonNull(limits, "limits");
        return m_maximum_tasks_per_execution == limits.getMaximumTaskCount()
                && m_maximum_resource_count == limits.getMaximumResourceCount()
                && m_maximum_frames_in_flight == limits.getMaximumInFlightExecutionCount();
    }

    public long getInstanceHandle() {
        return m_instance_handle;
    }

    public long getPhysicalDeviceHandle() {
        return m_physical_device_handle;
    }

    public long getLogicalDeviceHandle() {
        return m_logical_device_handle;
    }

    public long getGraphicsQueueHandle() {
        return m_graphics_queue_handle;
    }

    public long getPresentQueueHandle() {
        return m_present_queue_handle;
    }

    public long getSurfaceHandle() {
        return m_surface_handle;
    }

    public long getDeviceGeneration() {
        return m_device_generation;
    }

    public long getHostOwnerGeneration() {
        return m_host_owner_generation;
    }

    public int getGraphicsQueueFamily() {
        return m_graphics_queue_family;
    }

    public int getPresentQueueFamily() {
        return m_present_queue_family;
    }

    public int getWorkerCount() {
        return m_worker_count;
    }

    public int getQueueCapacity() {
        return m_queue_capacity;
    }

    public int getMaximumFramesInFlight() {
        return m_maximum_frames_in_flight;
    }

    public int getEnabledApplicationProgrammingInterfaceVersion() {
        return m_enabled_application_programming_interface_version;
    }

    public long getMaximumTasksPerExecution() {
        return m_maximum_tasks_per_execution;
    }

    public long getMaximumInputBytes() {
        return m_maximum_input_bytes;
    }

    public long getMaximumResourceCount() {
        return m_maximum_resource_count;
    }

    public long getEnabledCapabilityMask() {
        return m_enabled_capability_mask;
    }

    public long getShutdownTimeoutNanoseconds() {
        return m_shutdown_timeout_nanoseconds;
    }

    public long getMaximumReceiptCount() {
        return m_maximum_receipt_count;
    }

    public long getMaximumDescriptorCount() {
        return m_maximum_descriptor_count;
    }

    public long getMaximumBarrierCount() {
        return m_maximum_barrier_count;
    }
}
