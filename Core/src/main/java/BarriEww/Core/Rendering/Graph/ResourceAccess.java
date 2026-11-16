package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One declared access of one pass. It states the reference, mode, usage, initialization and store
 * contract, plus a source label used by diagnostics.
 */
public final class ResourceAccess {
    private final ResourceReference m_resource_reference;
    private final AccessMode m_access_mode;
    private final ResourceUsage m_usage;
    private final InitializationAction m_initialization_action;
    private final WriteCoverage m_write_coverage;
    private final ResourceStorePolicy m_store_policy;
    private final String m_source_description;

    /**
     * @param ResourceReference resourceReference Declared reference
     * @param AccessMode accessMode Read or write mode
     * @param ResourceUsage usage Single usage of this access
     * @param InitializationAction initializationAction Action applied before the pass
     * @param WriteCoverage writeCoverage What the pass proves about written content
     * @param ResourceStorePolicy storePolicy Whether results stay readable
     * @param String sourceDescription Non-blank label such as a material selection
     * @throws IllegalArgumentException When the combination is contradictory
     */
    public ResourceAccess(ResourceReference resourceReference, AccessMode accessMode,
                          ResourceUsage usage, InitializationAction initializationAction,
                          WriteCoverage writeCoverage, ResourceStorePolicy storePolicy,
                          String sourceDescription) {
        m_resource_reference = Objects.requireNonNull(resourceReference, "resourceReference");
        m_access_mode = Objects.requireNonNull(accessMode, "accessMode");
        m_usage = Objects.requireNonNull(usage, "usage");
        m_initialization_action = Objects.requireNonNull(initializationAction,
                "initializationAction");
        m_write_coverage = Objects.requireNonNull(writeCoverage, "writeCoverage");
        m_store_policy = Objects.requireNonNull(storePolicy, "storePolicy");
        if (sourceDescription == null || sourceDescription.isBlank()) {
            throw new IllegalArgumentException("sourceDescription must not be blank");
        }
        m_source_description = sourceDescription;
        validateCombination();
    }

    private void validateCombination() {
        if (m_access_mode == AccessMode.READ) {
            if (m_initialization_action != InitializationAction.NONE
                    || m_write_coverage != WriteCoverage.NO_DEFINED_CONTENT
                    || m_store_policy != ResourceStorePolicy.STORE) {
                throw new IllegalArgumentException(
                        "Read accesses accept only NONE, NO_DEFINED_CONTENT and STORE");
            }
            return;
        }
        if (m_write_coverage == WriteCoverage.NO_DEFINED_CONTENT) {
            throw new IllegalArgumentException("Write accesses must declare their coverage");
        }
        if (m_store_policy == ResourceStorePolicy.DISCARD
                && m_write_coverage == WriteCoverage.PRESERVE_UNWRITTEN) {
            throw new IllegalArgumentException(
                    "Discarding results cannot preserve unwritten content");
        }
        if (m_access_mode == AccessMode.READ_WRITE
                && m_initialization_action != InitializationAction.NONE) {
            throw new IllegalArgumentException(
                    "Read-write accesses cannot clear or discard content they must read");
        }
    }

    /**
     * @return ResourceReference Declared reference
     */
    public ResourceReference getResourceReference() {
        return m_resource_reference;
    }

    /**
     * @return AccessMode Declared mode
     */
    public AccessMode getAccessMode() {
        return m_access_mode;
    }

    /**
     * @return ResourceUsage Single declared usage
     */
    public ResourceUsage getUsage() {
        return m_usage;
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
     * @return String Non-blank diagnostic source label
     */
    public String getSourceDescription() {
        return m_source_description;
    }

    @Override
    public String toString() {
        return "ResourceAccess[" + m_resource_reference + ", " + m_access_mode + ", " + m_usage
                + ", " + m_initialization_action + ", " + m_write_coverage + ", " + m_store_policy
                + ", " + m_source_description + "]";
    }
}
