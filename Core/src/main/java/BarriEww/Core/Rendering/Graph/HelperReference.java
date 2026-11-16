package BarriEww.Core.Rendering.Graph;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Immutable reference to one trusted helper implementation and its configuration. It never
 * serializes Java closures or physical handles.
 */
public final class HelperReference {
    private static final int m_maximum_type_identifier_length = 128;

    private final String m_type_identifier;
    private final long m_implementation_revision;
    private final int m_configuration_schema_version;
    private final byte[] m_configuration_bytes;

    /**
     * @param String typeIdentifier Stable reverse-domain identifier; non-blank
     * @param long implementationRevision Implementation revision; positive
     * @param int configurationSchemaVersion Configuration schema version; positive
     * @param byte[] configurationBytes Configuration payload; copied, may be empty
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public HelperReference(String typeIdentifier, long implementationRevision,
                           int configurationSchemaVersion, byte[] configurationBytes) {
        if (typeIdentifier == null || typeIdentifier.isBlank()) {
            throw new IllegalArgumentException("typeIdentifier must not be blank");
        }
        if (typeIdentifier.length() > m_maximum_type_identifier_length) {
            throw new IllegalArgumentException(
                    "typeIdentifier exceeds the budget: " + typeIdentifier.length());
        }
        if (implementationRevision <= 0L) {
            throw new IllegalArgumentException(
                    "implementationRevision must be positive: " + implementationRevision);
        }
        if (configurationSchemaVersion <= 0) {
            throw new IllegalArgumentException(
                    "configurationSchemaVersion must be positive: " + configurationSchemaVersion);
        }
        m_type_identifier = typeIdentifier;
        m_implementation_revision = implementationRevision;
        m_configuration_schema_version = configurationSchemaVersion;
        m_configuration_bytes = Objects.requireNonNull(configurationBytes, "configurationBytes")
                .clone();
    }

    /**
     * @return String Stable reverse-domain type identifier
     */
    public String getTypeIdentifier() {
        return m_type_identifier;
    }

    /**
     * @return long Implementation revision
     */
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    /**
     * @return int Configuration schema version
     */
    public int getConfigurationSchemaVersion() {
        return m_configuration_schema_version;
    }

    /**
     * @return byte[] Defensive copy of the configuration payload
     */
    public byte[] getConfigurationBytes() {
        return m_configuration_bytes.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof HelperReference otherReference)) {
            return false;
        }
        return m_type_identifier.equals(otherReference.m_type_identifier)
                && m_implementation_revision == otherReference.m_implementation_revision
                && m_configuration_schema_version == otherReference.m_configuration_schema_version
                && java.util.Arrays.equals(m_configuration_bytes,
                        otherReference.m_configuration_bytes);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(m_type_identifier, m_implementation_revision,
                m_configuration_schema_version) + java.util.Arrays.hashCode(m_configuration_bytes);
    }

    @Override
    public String toString() {
        return "HelperReference[" + m_type_identifier + ", revision="
                + m_implementation_revision + ", schema=" + m_configuration_schema_version + "]";
    }
}
