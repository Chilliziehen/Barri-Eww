package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Objects;

/**
 * @note ThreadSafety: Compiler-thread private value; never published.
 * One dense, non-overlapping analyzer cell of a canonical resource. The index is compile-local and
 * is neither a logical identity nor a descriptor slot.
 */
final class ResourcePartition {
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_range;
    private final int m_partition_index;

    ResourcePartition(ResourceHandle resourceHandle, ResourceRange range, int partitionIndex) {
        if (partitionIndex < 0) {
            throw new IllegalArgumentException(
                    "partitionIndex must not be negative: " + partitionIndex);
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_range = Objects.requireNonNull(range, "range");
        m_partition_index = partitionIndex;
    }

    ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    ResourceRange getRange() {
        return m_range;
    }

    int getPartitionIndex() {
        return m_partition_index;
    }
}
