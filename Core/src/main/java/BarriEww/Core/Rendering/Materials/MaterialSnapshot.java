package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable wrapper; borrowed from the execution asset snapshot.
 * Exact material version plus its optional instance overrides. It borrows the execution asset
 * snapshot and never closes it; selection and task building must not read the asset manager again.
 */
public final class MaterialSnapshot {
    private final AssetSnapshot m_asset_snapshot;
    private final AssetVersionReference m_material_version;
    private final RenderMaterial m_material;
    private final MaterialInstance m_instance;

    /**
     * @param AssetSnapshot assetSnapshot Execution asset snapshot that owns the versions
     * @param AssetVersionReference materialVersion Exact material version reference
     * @param RenderMaterial material Decoded material content
     * @param MaterialInstance instance Instance overrides, or null
     * @throws IllegalArgumentException When an override does not fit the parameter schema
     */
    MaterialSnapshot(AssetSnapshot assetSnapshot, AssetVersionReference materialVersion,
                     RenderMaterial material, MaterialInstance instance) {
        m_asset_snapshot = Objects.requireNonNull(assetSnapshot, "assetSnapshot");
        m_material_version = Objects.requireNonNull(materialVersion, "materialVersion");
        m_material = Objects.requireNonNull(material, "material");
        m_instance = instance;
        if (instance != null) {
            requireFittingOverrides(instance, material);
        }
    }

    /**
     * @return AssetSnapshot Execution asset snapshot
     */
    public AssetSnapshot getAssetSnapshot() {
        return m_asset_snapshot;
    }

    /**
     * @return AssetVersionReference Exact material version reference
     */
    public AssetVersionReference getMaterialVersion() {
        return m_material_version;
    }

    /**
     * @return RenderMaterial Decoded material content
     */
    public RenderMaterial getMaterial() {
        return m_material;
    }

    /**
     * @return MaterialInstance Instance overrides, or null
     */
    public MaterialInstance getInstance() {
        return m_instance;
    }

    private static void requireFittingOverrides(MaterialInstance instance,
                                                RenderMaterial material) {
        MaterialParameterSchema schema = material.getParameterSchema();
        for (Map.Entry<String, byte[]> overrideEntry
                : instance.getParameterOverrides().entrySet()) {
            MaterialParameterDefinition definition = null;
            for (MaterialParameterDefinition candidateDefinition : schema.getDefinitions()) {
                if (candidateDefinition.getName().equals(overrideEntry.getKey())) {
                    definition = candidateDefinition;
                    break;
                }
            }
            if (definition == null) {
                throw new IllegalArgumentException(
                        "Override names an unknown parameter: " + overrideEntry.getKey());
            }
            if (overrideEntry.getValue().length != definition.getByteSize()) {
                throw new IllegalArgumentException("Override for " + overrideEntry.getKey()
                        + " has " + overrideEntry.getValue().length + " bytes but needs "
                        + definition.getByteSize());
            }
        }
        for (String channelName : instance.getTextureOverrides().keySet()) {
            boolean isKnownChannel = material.getTextureChannels().stream()
                    .anyMatch(channel -> channel.getName().equals(channelName));
            if (!isKnownChannel) {
                throw new IllegalArgumentException(
                        "Override names an unknown texture channel: " + channelName);
            }
        }
    }
}
