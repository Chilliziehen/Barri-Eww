package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Exact shader version plus the implementation chosen for one purpose. The feature map takes part
 * in the variant key.
 */
public final class ShaderSelection {
    private final AssetVersionReference m_shader_version;
    private final ShaderUsageImplementation m_implementation;
    private final Map<String, Boolean> m_feature_values;

    /**
     * @param AssetVersionReference shaderVersion Exact shader asset version
     * @param ShaderUsageImplementation implementation Chosen purpose implementation
     * @param Map<String, Boolean> featureValues Immutable feature switches
     */
    public ShaderSelection(AssetVersionReference shaderVersion,
                           ShaderUsageImplementation implementation,
                           Map<String, Boolean> featureValues) {
        m_shader_version = Objects.requireNonNull(shaderVersion, "shaderVersion");
        m_implementation = Objects.requireNonNull(implementation, "implementation");
        m_feature_values = Map.copyOf(Objects.requireNonNull(featureValues, "featureValues"));
    }

    /**
     * @return AssetVersionReference Exact shader asset version
     */
    public AssetVersionReference getShaderVersion() {
        return m_shader_version;
    }

    /**
     * @return ShaderUsageImplementation Chosen purpose implementation
     */
    public ShaderUsageImplementation getImplementation() {
        return m_implementation;
    }

    /**
     * @return Map<String, Boolean> Immutable feature switches
     */
    public Map<String, Boolean> getFeatureValues() {
        return m_feature_values;
    }
}
