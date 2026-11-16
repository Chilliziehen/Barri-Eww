package BarriEww.Core.Rendering.Extensions;

import java.util.Objects;

/**
 * @note ThreadSafety: Mutable bookkeeping owned by the registry; guarded by the registry's
 * coordination-thread-only contract.
 * One registered helper factory with its live lease count. The key is the exact triple of type
 * identifier, implementation revision and configuration schema version.
 */
final class HelperRegistration {
    private final String m_type_identifier;
    private final long m_implementation_revision;
    private final int m_configuration_schema_version;
    private final PassExecutionHelperFactory m_factory;
    private int m_live_lease_count;
    private boolean m_is_retired;
    private boolean m_is_removed;

    HelperRegistration(String typeIdentifier, long implementationRevision,
                       int configurationSchemaVersion, PassExecutionHelperFactory factory) {
        m_type_identifier = Objects.requireNonNull(typeIdentifier, "typeIdentifier");
        m_implementation_revision = implementationRevision;
        m_configuration_schema_version = configurationSchemaVersion;
        m_factory = Objects.requireNonNull(factory, "factory");
    }

    String getTypeIdentifier() {
        return m_type_identifier;
    }

    long getImplementationRevision() {
        return m_implementation_revision;
    }

    int getConfigurationSchemaVersion() {
        return m_configuration_schema_version;
    }

    PassExecutionHelperFactory getFactory() {
        return m_factory;
    }

    int getLiveLeaseCount() {
        return m_live_lease_count;
    }

    boolean isRetired() {
        return m_is_retired;
    }

    boolean isRemoved() {
        return m_is_removed;
    }

    void markRetired() {
        m_is_retired = true;
    }

    void retain() {
        m_live_lease_count++;
    }

    boolean release() {
        if (m_live_lease_count <= 0) {
            throw new IllegalStateException("Helper lease counter underflow");
        }
        m_live_lease_count--;
        return m_live_lease_count == 0;
    }

    void markRemoved() {
        m_is_removed = true;
    }

    boolean matches(String typeIdentifier, long implementationRevision,
                    int configurationSchemaVersion) {
        return m_type_identifier.equals(typeIdentifier)
                && m_implementation_revision == implementationRevision
                && m_configuration_schema_version == configurationSchemaVersion;
    }
}
