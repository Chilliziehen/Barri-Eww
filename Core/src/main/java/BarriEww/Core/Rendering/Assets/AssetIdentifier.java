package BarriEww.Core.Rendering.Assets;

import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Stable identity of one asset. A file path or a content hash never substitutes for it.
 */
public final class AssetIdentifier {
    private static final int m_maximum_identifier_length = 256;

    private final String m_namespace;
    private final String m_value;

    /**
     * @param String namespace Asset namespace; non-blank and within budget
     * @param String value Stable value inside that namespace; non-blank and within budget
     * @throws IllegalArgumentException When a part is blank or exceeds the budget
     */
    public AssetIdentifier(String namespace, String value) {
        if (namespace == null || namespace.isBlank() || namespace.length() > m_maximum_identifier_length) {
            throw new IllegalArgumentException("Asset namespace is blank or exceeds its budget");
        }
        if (value == null || value.isBlank() || value.length() > m_maximum_identifier_length) {
            throw new IllegalArgumentException("Asset value is blank or exceeds its budget");
        }
        m_namespace = namespace;
        m_value = value;
    }

    /**
     * @return String Asset namespace
     */
    public String getNamespace() {
        return m_namespace;
    }

    /**
     * @return String Stable value inside the namespace
     */
    public String getValue() {
        return m_value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AssetIdentifier otherIdentifier)) {
            return false;
        }
        return m_namespace.equals(otherIdentifier.m_namespace)
                && m_value.equals(otherIdentifier.m_value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_namespace, m_value);
    }

    @Override
    public String toString() {
        return "AssetIdentifier[" + m_namespace + ":" + m_value + "]";
    }
}
