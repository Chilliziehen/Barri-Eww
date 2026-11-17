package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a frame plan.
 * Execution-order lifetime of one canonical resource. It informs allocation planning and never
 * authorizes GPU reuse on its own.
 */
public final class ResourceLifetime {
    private final ResourceHandle m_resource_handle;
    private final int m_first_execution_order_index;
    private final int m_last_execution_order_index;
    private final Set<ResourceUsage> m_required_usages;
    private final boolean m_is_exported;
    private final boolean m_is_externally_owned;

    /**
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param int firstExecutionOrderIndex First use; -1 only for exported resources without uses
     * @param int lastExecutionOrderIndex Last use; -1 only for exported resources without uses
     * @param Set<ResourceUsage> requiredUsages Usages required across the lifetime
     * @param boolean isExported Whether a graph output exports this resource
     * @param boolean isExternallyOwned Whether the backing belongs to the host
     * @throws IllegalArgumentException When the interval or the -1 rule is violated
     */
    public ResourceLifetime(ResourceHandle resourceHandle, int firstExecutionOrderIndex,
                            int lastExecutionOrderIndex, Set<ResourceUsage> requiredUsages,
                            boolean isExported, boolean isExternallyOwned) {
        boolean isUnusedExport = firstExecutionOrderIndex == -1
                && lastExecutionOrderIndex == -1;
        if (isUnusedExport) {
            if (!isExported) {
                throw new IllegalArgumentException(
                        "Only exported resources may have no execution use");
            }
        } else if (firstExecutionOrderIndex < 0 || lastExecutionOrderIndex < 0
                || firstExecutionOrderIndex > lastExecutionOrderIndex) {
            throw new IllegalArgumentException(
                    "Lifetime needs 0 <= first <= last: " + firstExecutionOrderIndex + ".."
                            + lastExecutionOrderIndex);
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_first_execution_order_index = firstExecutionOrderIndex;
        m_last_execution_order_index = lastExecutionOrderIndex;
        m_required_usages = Set.copyOf(Objects.requireNonNull(requiredUsages, "requiredUsages"));
        m_is_exported = isExported;
        m_is_externally_owned = isExternallyOwned;
    }

    /**
     * @return ResourceHandle Canonical leaf
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return int First execution order index, or -1
     */
    public int getFirstExecutionOrderIndex() {
        return m_first_execution_order_index;
    }

    /**
     * @return int Last execution order index, or -1
     */
    public int getLastExecutionOrderIndex() {
        return m_last_execution_order_index;
    }

    /**
     * @return Set<ResourceUsage> Usages required across the lifetime
     */
    public Set<ResourceUsage> getRequiredUsages() {
        return m_required_usages;
    }

    /**
     * @return boolean Whether a graph output exports this resource
     */
    public boolean isExported() {
        return m_is_exported;
    }

    /**
     * @return boolean Whether the backing belongs to the host
     */
    public boolean isExternallyOwned() {
        return m_is_externally_owned;
    }
}
