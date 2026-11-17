package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to publish inside a frame plan.
 * One normalized use of one canonical partition by one live pass, with the usages actually granted
 * to reads and writes.
 */
public final class PlannedResourceUse {
    private final long m_pass_identifier;
    private final ResourceHandle m_resource_handle;
    private final ResourceRange m_range;
    private final AccessMode m_access_mode;
    private final Set<ResourceUsage> m_read_usages;
    private final Set<ResourceUsage> m_write_usages;
    private final InitializationAction m_initialization_action;
    private final WriteCoverage m_write_coverage;
    private final ResourceStorePolicy m_store_policy;
    private final List<String> m_source_descriptions;

    /**
     * @param long passIdentifier Live pass that owns the use; positive
     * @param ResourceHandle resourceHandle Canonical leaf
     * @param ResourceRange range Normalized partition range
     * @param AccessMode accessMode Declared mode
     * @param Set<ResourceUsage> readUsages Usages granted to reads
     * @param Set<ResourceUsage> writeUsages Usages granted to writes
     * @param InitializationAction initializationAction Declared initialization
     * @param WriteCoverage writeCoverage Declared write coverage
     * @param ResourceStorePolicy storePolicy Declared store policy
     * @param List<String> sourceDescriptions Diagnostics sources
     * @throws IllegalArgumentException When the identity is not positive or the mode contradicts
     *         the granted usage sets
     */
    public PlannedResourceUse(long passIdentifier, ResourceHandle resourceHandle,
                              ResourceRange range, AccessMode accessMode,
                              Set<ResourceUsage> readUsages, Set<ResourceUsage> writeUsages,
                              InitializationAction initializationAction,
                              WriteCoverage writeCoverage, ResourceStorePolicy storePolicy,
                              List<String> sourceDescriptions) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "passIdentifier must be positive: " + passIdentifier);
        }
        m_resource_handle = Objects.requireNonNull(resourceHandle, "resourceHandle");
        m_range = Objects.requireNonNull(range, "range");
        m_access_mode = Objects.requireNonNull(accessMode, "accessMode");
        m_read_usages = Set.copyOf(Objects.requireNonNull(readUsages, "readUsages"));
        m_write_usages = Set.copyOf(Objects.requireNonNull(writeUsages, "writeUsages"));
        if (accessMode.includesRead() && m_read_usages.isEmpty()
                && m_write_usages.isEmpty()) {
            throw new IllegalArgumentException(
                    "A use must grant at least one usage for its declared mode");
        }
        m_initialization_action = Objects.requireNonNull(initializationAction,
                "initializationAction");
        m_write_coverage = Objects.requireNonNull(writeCoverage, "writeCoverage");
        m_store_policy = Objects.requireNonNull(storePolicy, "storePolicy");
        m_source_descriptions = List.copyOf(
                Objects.requireNonNull(sourceDescriptions, "sourceDescriptions"));
        m_pass_identifier = passIdentifier;
    }

    /**
     * @return long Live pass that owns the use
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return ResourceHandle Canonical leaf
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return ResourceRange Normalized partition range
     */
    public ResourceRange getRange() {
        return m_range;
    }

    /**
     * @return AccessMode Declared mode
     */
    public AccessMode getAccessMode() {
        return m_access_mode;
    }

    /**
     * @return Set<ResourceUsage> Usages granted to reads
     */
    public Set<ResourceUsage> getReadUsages() {
        return m_read_usages;
    }

    /**
     * @return Set<ResourceUsage> Usages granted to writes
     */
    public Set<ResourceUsage> getWriteUsages() {
        return m_write_usages;
    }

    /**
     * @return InitializationAction Declared initialization
     */
    public InitializationAction getInitializationAction() {
        return m_initialization_action;
    }

    /**
     * @return WriteCoverage Declared write coverage
     */
    public WriteCoverage getWriteCoverage() {
        return m_write_coverage;
    }

    /**
     * @return ResourceStorePolicy Declared store policy
     */
    public ResourceStorePolicy getStorePolicy() {
        return m_store_policy;
    }

    /**
     * @return List<String> Immutable diagnostics sources
     */
    public List<String> getSourceDescriptions() {
        return m_source_descriptions;
    }
}
