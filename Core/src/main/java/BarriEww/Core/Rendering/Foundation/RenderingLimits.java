package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable configuration value; one instance is captured per execution.
 * Per-execution budgets. Values are development defaults, not hardware limits, and never act as
 * a performance promise.
 */
public final class RenderingLimits {
    private final int m_maximum_pass_count;
    private final int m_maximum_resource_count;
    private final int m_maximum_resource_access_count;
    private final int m_maximum_resource_partition_count;
    private final int m_maximum_task_count;
    private final long m_maximum_upload_byte_count;
    private final long m_maximum_command_byte_count;
    private final int m_maximum_in_flight_execution_count;
    private final int m_maximum_replan_attempt_count;
    private final int m_maximum_history_version_count;
    private final int m_maximum_asset_dependency_depth;
    private final long m_maximum_retired_byte_count;

    /**
     * @param int maximumPassCount Maximum Pass nodes after expansion; positive
     * @param int maximumResourceCount Maximum registered logical resources; positive
     * @param int maximumResourceAccessCount Maximum normalized accesses; positive
     * @param int maximumResourcePartitionCount Maximum partitions per resource; positive
     * @param int maximumTaskCount Maximum tasks produced by BuildTasks; positive
     * @param long maximumUploadByteCount Maximum uploaded bytes per execution; positive
     * @param long maximumCommandByteCount Maximum recorded command bytes; positive
     * @param int maximumInFlightExecutionCount Maximum overlapping executions; positive
     * @param int maximumReplanAttemptCount Maximum bounded replans; positive
     * @param int maximumHistoryVersionCount Maximum retained history versions; positive
     * @param int maximumAssetDependencyDepth Maximum asset dependency depth; positive
     * @param long maximumRetiredByteCount Retirement pressure budget in bytes; positive
     * @throws IllegalArgumentException When a value is not positive
     */
    public RenderingLimits(int maximumPassCount, int maximumResourceCount,
                           int maximumResourceAccessCount,
                           int maximumResourcePartitionCount, int maximumTaskCount,
                           long maximumUploadByteCount, long maximumCommandByteCount,
                           int maximumInFlightExecutionCount, int maximumReplanAttemptCount,
                           int maximumHistoryVersionCount, int maximumAssetDependencyDepth,
                           long maximumRetiredByteCount) {
        m_maximum_pass_count = requirePositive(maximumPassCount, "maximumPassCount");
        m_maximum_resource_count = requirePositive(maximumResourceCount, "maximumResourceCount");
        m_maximum_resource_access_count =
                requirePositive(maximumResourceAccessCount, "maximumResourceAccessCount");
        m_maximum_resource_partition_count = requirePositive(maximumResourcePartitionCount,
                "maximumResourcePartitionCount");
        m_maximum_task_count = requirePositive(maximumTaskCount, "maximumTaskCount");
        m_maximum_upload_byte_count =
                requirePositive(maximumUploadByteCount, "maximumUploadByteCount");
        m_maximum_command_byte_count =
                requirePositive(maximumCommandByteCount, "maximumCommandByteCount");
        m_maximum_in_flight_execution_count = requirePositive(maximumInFlightExecutionCount,
                "maximumInFlightExecutionCount");
        m_maximum_replan_attempt_count =
                requirePositive(maximumReplanAttemptCount, "maximumReplanAttemptCount");
        m_maximum_history_version_count =
                requirePositive(maximumHistoryVersionCount, "maximumHistoryVersionCount");
        m_maximum_asset_dependency_depth =
                requirePositive(maximumAssetDependencyDepth, "maximumAssetDependencyDepth");
        m_maximum_retired_byte_count =
                requirePositive(maximumRetiredByteCount, "maximumRetiredByteCount");
    }

    /**
     * @return RenderingLimits Development baseline used when no configuration is supplied
     */
    public static RenderingLimits createDevelopmentDefaults() {
        return new RenderingLimits(512, 65536, 262144, 65536, 16384, 268435456L,
                67108864L, 3, 2, 8, 128, 536870912L);
    }

    /**
     * @param int inFlightExecutionCount New maximum overlapping executions
     * @return RenderingLimits Copy carrying every other budget unchanged
     */
    public RenderingLimits withInFlightExecutionCount(int inFlightExecutionCount) {
        return new RenderingLimits(m_maximum_pass_count, m_maximum_resource_count,
                m_maximum_resource_access_count, m_maximum_resource_partition_count,
                m_maximum_task_count, m_maximum_upload_byte_count, m_maximum_command_byte_count,
                inFlightExecutionCount, m_maximum_replan_attempt_count,
                m_maximum_history_version_count, m_maximum_asset_dependency_depth,
                m_maximum_retired_byte_count);
    }

    /**
     * @return int Maximum Pass nodes
     */
    public int getMaximumPassCount() {
        return m_maximum_pass_count;
    }

    /**
     * @return int Maximum logical resources
     */
    public int getMaximumResourceCount() {
        return m_maximum_resource_count;
    }

    /**
     * @return int Maximum normalized accesses
     */
    public int getMaximumResourceAccessCount() {
        return m_maximum_resource_access_count;
    }

    /**
     * @return int Maximum partitions per resource
     */
    public int getMaximumResourcePartitionCount() {
        return m_maximum_resource_partition_count;
    }

    /**
     * @return int Maximum generated tasks
     */
    public int getMaximumTaskCount() {
        return m_maximum_task_count;
    }

    /**
     * @return long Maximum uploaded bytes per execution
     */
    public long getMaximumUploadByteCount() {
        return m_maximum_upload_byte_count;
    }

    /**
     * @return long Maximum recorded command bytes
     */
    public long getMaximumCommandByteCount() {
        return m_maximum_command_byte_count;
    }

    /**
     * @return int Maximum overlapping executions
     */
    public int getMaximumInFlightExecutionCount() {
        return m_maximum_in_flight_execution_count;
    }

    /**
     * @return int Maximum bounded replans
     */
    public int getMaximumReplanAttemptCount() {
        return m_maximum_replan_attempt_count;
    }

    /**
     * @return int Maximum retained history versions
     */
    public int getMaximumHistoryVersionCount() {
        return m_maximum_history_version_count;
    }

    /**
     * @return int Maximum asset dependency depth
     */
    public int getMaximumAssetDependencyDepth() {
        return m_maximum_asset_dependency_depth;
    }

    /**
     * @return long Retirement pressure budget in bytes
     */
    public long getMaximumRetiredByteCount() {
        return m_maximum_retired_byte_count;
    }

    private static int requirePositive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }

    private static long requirePositive(long value, String name) {
        if (value <= 0L) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
        return value;
    }
}
