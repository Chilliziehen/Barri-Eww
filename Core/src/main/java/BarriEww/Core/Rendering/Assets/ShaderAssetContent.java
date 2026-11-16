package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Materials.ShaderUsageImplementation;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Decoded shader asset: one compiled implementation per supported purpose plus the explicit
 * dependency closure (includes and generated artifacts), never undeclared file reads.
 */
public final class ShaderAssetContent implements AssetContent {
    private final List<ShaderUsageImplementation> m_implementations;
    private final List<AssetIdentifier> m_dependencies;

    /**
     * @param List<ShaderUsageImplementation> implementations Implementations in asset order
     * @param List<AssetIdentifier> dependencies Explicit dependency identities
     * @throws IllegalArgumentException When a purpose repeats
     */
    public ShaderAssetContent(List<ShaderUsageImplementation> implementations,
                              List<AssetIdentifier> dependencies) {
        List<ShaderUsageImplementation> copiedImplementations = List.copyOf(
                Objects.requireNonNull(implementations, "implementations"));
        long distinctPurposes = copiedImplementations.stream()
                .map(ShaderUsageImplementation::getPurpose).distinct().count();
        if (distinctPurposes != copiedImplementations.size()) {
            throw new IllegalArgumentException(
                    "A shader asset carries at most one implementation per purpose");
        }
        m_implementations = copiedImplementations;
        m_dependencies = List.copyOf(Objects.requireNonNull(dependencies, "dependencies"));
    }

    /**
     * @return AssetType Always SHADER
     */
    @Override
    public AssetType getAssetType() {
        return AssetType.SHADER;
    }

    /**
     * @return List<AssetIdentifier> Immutable explicit dependency closure
     */
    @Override
    public List<AssetIdentifier> getDependencies() {
        return m_dependencies;
    }

    /**
     * @return List<ShaderUsageImplementation> Immutable implementations
     */
    public List<ShaderUsageImplementation> getImplementations() {
        return m_implementations;
    }
}
