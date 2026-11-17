package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Instance of a base material: extra parameter values and texture overrides. Only schema-declared
 * parameters and channels may be overridden; unchanged channels are not copied.
 */
public final class MaterialInstance {
    private final AssetIdentifier m_base_material;
    private final long m_instance_version;
    private final Map<String, byte[]> m_parameter_overrides;
    private final Map<String, MaterialTextureChannel> m_texture_overrides;

    /**
     * @param AssetIdentifier baseMaterial Base material asset identity
     * @param long instanceVersion Instance version; positive
     * @param Map<String, byte[]> parameterOverrides Parameter overrides; values are deep copied
     * @param Map<String, MaterialTextureChannel> textureOverrides Texture channel overrides
     * @throws IllegalArgumentException When the version is not positive
     */
    public MaterialInstance(AssetIdentifier baseMaterial, long instanceVersion,
                            Map<String, byte[]> parameterOverrides,
                            Map<String, MaterialTextureChannel> textureOverrides) {
        if (instanceVersion <= 0L) {
            throw new IllegalArgumentException(
                    "instanceVersion must be positive: " + instanceVersion);
        }
        m_base_material = Objects.requireNonNull(baseMaterial, "baseMaterial");
        m_instance_version = instanceVersion;
        Map<String, byte[]> copiedOverrides = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> overrideEntry : Objects.requireNonNull(parameterOverrides,
                "parameterOverrides").entrySet()) {
            copiedOverrides.put(overrideEntry.getKey(),
                    Objects.requireNonNull(overrideEntry.getValue(), "overrideBytes").clone());
        }
        m_parameter_overrides = Map.copyOf(copiedOverrides);
        m_texture_overrides = Map.copyOf(
                Objects.requireNonNull(textureOverrides, "textureOverrides"));
    }

    /**
     * @return AssetIdentifier Base material asset identity
     */
    public AssetIdentifier getBaseMaterial() {
        return m_base_material;
    }

    /**
     * @return long Instance version
     */
    public long getInstanceVersion() {
        return m_instance_version;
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

    /**
     * @return Map<String, MaterialTextureChannel> Immutable texture overrides
     */
    public Map<String, MaterialTextureChannel> getTextureOverrides() {
        return m_texture_overrides;
    }
}
