package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Assets.AssetContent;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetType;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Decoded material: shader identity, parameter schema and defaults, texture channels, supported
 * purposes, render state and feature switches. It is CPU content and owns no GPU object.
 */
public final class RenderMaterial implements AssetContent {
    private final AssetIdentifier m_shader_identifier;
    private final MaterialParameterSchema m_parameter_schema;
    private final byte[] m_parameter_bytes;
    private final List<MaterialTextureChannel> m_texture_channels;
    private final Set<MaterialPurpose> m_supported_purposes;
    private final MaterialRenderState m_render_state;
    private final Map<String, Boolean> m_feature_values;

    /**
     * @param AssetIdentifier shaderIdentifier Shader asset this material uses
     * @param MaterialParameterSchema parameterSchema Parameter block layout
     * @param byte[] parameterBytes Default parameter values; length must equal the block size
     * @param List<MaterialTextureChannel> textureChannels Texture channels with unique names
     * @param Set<MaterialPurpose> supportedPurposes Purposes this material supports
     * @param MaterialRenderState renderState Depth, cull and classification state
     * @param Map<String, Boolean> featureValues Feature switches
     * @throws IllegalArgumentException When a name repeats, a length differs or a set is empty
     */
    public RenderMaterial(AssetIdentifier shaderIdentifier,
                          MaterialParameterSchema parameterSchema, byte[] parameterBytes,
                          List<MaterialTextureChannel> textureChannels,
                          Set<MaterialPurpose> supportedPurposes,
                          MaterialRenderState renderState, Map<String, Boolean> featureValues) {
        m_shader_identifier = Objects.requireNonNull(shaderIdentifier, "shaderIdentifier");
        m_parameter_schema = Objects.requireNonNull(parameterSchema, "parameterSchema");
        Objects.requireNonNull(parameterBytes, "parameterBytes");
        if (parameterBytes.length != parameterSchema.getByteSize()) {
            throw new IllegalArgumentException("Parameter bytes must match the schema block size");
        }
        List<MaterialTextureChannel> copiedChannels = List.copyOf(
                Objects.requireNonNull(textureChannels, "textureChannels"));
        Set<String> channelNames = new LinkedHashSet<>();
        for (MaterialTextureChannel channel : copiedChannels) {
            if (!channelNames.add(channel.getName())) {
                throw new IllegalArgumentException("Duplicate texture channel: " + channel.getName());
            }
        }
        Set<MaterialPurpose> copiedPurposes = Set.copyOf(
                Objects.requireNonNull(supportedPurposes, "supportedPurposes"));
        if (copiedPurposes.isEmpty()) {
            throw new IllegalArgumentException("A material must support at least one purpose");
        }
        m_parameter_bytes = parameterBytes.clone();
        m_texture_channels = copiedChannels;
        m_supported_purposes = copiedPurposes;
        m_render_state = Objects.requireNonNull(renderState, "renderState");
        m_feature_values = Map.copyOf(Objects.requireNonNull(featureValues, "featureValues"));
    }

    /**
     * @return AssetType Always MATERIAL
     */
    @Override
    public AssetType getAssetType() {
        return AssetType.MATERIAL;
    }

    /**
     * @return List<AssetIdentifier> Shader plus asset texture channels, deduplicated
     */
    @Override
    public List<AssetIdentifier> getDependencies() {
        List<AssetIdentifier> dependencies = new ArrayList<>();
        LinkedHashSet<AssetIdentifier> uniqueDependencies = new LinkedHashSet<>();
        uniqueDependencies.add(m_shader_identifier);
        for (MaterialTextureChannel channel : m_texture_channels) {
            if (channel.getAssetIdentifier() != null) {
                uniqueDependencies.add(channel.getAssetIdentifier());
            }
        }
        dependencies.addAll(uniqueDependencies);
        return List.copyOf(dependencies);
    }

    /**
     * @return AssetIdentifier Shader asset this material uses
     */
    public AssetIdentifier getShaderIdentifier() {
        return m_shader_identifier;
    }

    /**
     * @return MaterialParameterSchema Parameter block layout
     */
    public MaterialParameterSchema getParameterSchema() {
        return m_parameter_schema;
    }

    /**
     * @return byte[] Defensive copy of the default parameter values
     */
    public byte[] getParameterBytes() {
        return m_parameter_bytes.clone();
    }

    /**
     * @return List<MaterialTextureChannel> Immutable texture channels
     */
    public List<MaterialTextureChannel> getTextureChannels() {
        return m_texture_channels;
    }

    /**
     * @return Set<MaterialPurpose> Immutable supported purposes
     */
    public Set<MaterialPurpose> getSupportedPurposes() {
        return m_supported_purposes;
    }

    /**
     * @return MaterialRenderState Depth, cull and classification state
     */
    public MaterialRenderState getRenderState() {
        return m_render_state;
    }

    /**
     * @return Map<String, Boolean> Immutable feature switches
     */
    public Map<String, Boolean> getFeatureValues() {
        return m_feature_values;
    }
}
