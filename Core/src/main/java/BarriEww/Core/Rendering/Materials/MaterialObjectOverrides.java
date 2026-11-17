package BarriEww.Core.Rendering.Materials;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Per-object parameter overrides. High-frequency object fields such as the transform belong to the
 * scene and never force a new shared material version.
 */
public final class MaterialObjectOverrides {
    private final long m_object_identifier;
    private final long m_override_version;
    private final Map<String, byte[]> m_parameter_overrides;

    /**
     * @param long objectIdentifier Object the overrides belong to; non-negative
     * @param long overrideVersion Override version; positive
     * @param Map<String, byte[]> parameterOverrides Parameter overrides; values are deep copied
     * @throws IllegalArgumentException When an identity or version is out of range
     */
    public MaterialObjectOverrides(long objectIdentifier, long overrideVersion,
                                   Map<String, byte[]> parameterOverrides) {
        if (objectIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "objectIdentifier must not be negative: " + objectIdentifier);
        }
        if (overrideVersion <= 0L) {
            throw new IllegalArgumentException(
                    "overrideVersion must be positive: " + overrideVersion);
        }
        Map<String, byte[]> copiedOverrides = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> overrideEntry : java.util.Objects.requireNonNull(
                parameterOverrides, "parameterOverrides").entrySet()) {
            copiedOverrides.put(overrideEntry.getKey(),
                    java.util.Objects.requireNonNull(overrideEntry.getValue(), "overrideBytes")
                            .clone());
        }
        m_object_identifier = objectIdentifier;
        m_override_version = overrideVersion;
        m_parameter_overrides = Map.copyOf(copiedOverrides);
    }

    /**
     * @return long Object the overrides belong to
     */
    public long getObjectIdentifier() {
        return m_object_identifier;
    }

    /**
     * @return long Override version
     */
    public long getOverrideVersion() {
        return m_override_version;
    }

    /**
     * @return Map<String, byte[]> Defensive copy of the parameter overrides
     */
    public Map<String, byte[]> getParameterOverrides() {
        Map<String, byte[]> copiedOverrides = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> overrideEntry : m_parameter_overrides.entrySet()) {
            copiedOverrides.put(overrideEntry.getKey(), overrideEntry.getValue().clone());
        }
        return Map.copyOf(copiedOverrides);
    }
}
