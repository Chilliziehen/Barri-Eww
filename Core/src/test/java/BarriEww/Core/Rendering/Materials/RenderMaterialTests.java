package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetType;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for material parameter schemas, texture channels and decoded materials. */
class RenderMaterialTests {

    private static SamplerDescription createSampler() {
        return new SamplerDescription(SamplerFilter.LINEAR, SamplerFilter.LINEAR,
                SamplerFilter.NEAREST, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT,
                SamplerAddressMode.REPEAT, 0.0f, 4.0f, 0.0f, 1.0f, false, false,
                CommandStreamCompareOperation.LESS, SamplerBorderColor.OPAQUE_BLACK);
    }

    private static MaterialRenderState createRenderState() {
        return new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                CommandStreamFrontFace.COUNTER_CLOCKWISE);
    }

    private static MaterialParameterSchema createSchema() {
        return new MaterialParameterSchema(1L, 16, List.of(
                new MaterialParameterDefinition("tint", MaterialParameterType.FLOAT_VECTOR_FOUR, 1,
                        0, 16)));
    }

    @Test
    void parameterSchemaRejectsOverlapAndOverflow() {
        MaterialParameterSchema schema = createSchema();
        assertEquals(1L, schema.getInterfaceVersion());
        assertEquals(16, schema.getByteSize());
        assertEquals(1, schema.getDefinitions().size());

        assertThrows(IllegalArgumentException.class, () -> new MaterialParameterSchema(1L, 8,
                List.of(new MaterialParameterDefinition("tint",
                        MaterialParameterType.FLOAT_VECTOR_FOUR, 1, 0, 16))));
        assertThrows(IllegalArgumentException.class, () -> new MaterialParameterSchema(1L, 32,
                List.of(new MaterialParameterDefinition("a", MaterialParameterType.FLOAT, 1, 0, 8),
                        new MaterialParameterDefinition("b", MaterialParameterType.FLOAT, 1, 4,
                                8))));
        assertThrows(IllegalArgumentException.class, () -> new MaterialParameterSchema(1L, 32,
                List.of(new MaterialParameterDefinition("a", MaterialParameterType.FLOAT, 1, 0, 4),
                        new MaterialParameterDefinition("a", MaterialParameterType.FLOAT, 1, 8,
                                4))));
        assertThrows(IllegalArgumentException.class, () -> new MaterialParameterSchema(0L, 32,
                List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialParameterDefinition(" ", MaterialParameterType.FLOAT, 1, 0, 4));
    }

    @Test
    void textureChannelRequiresExactlyOneReferenceKind() {
        AssetIdentifier textureIdentifier = new AssetIdentifier("barrieww", "texture/stone");
        MaterialTextureChannel assetChannel = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, textureIdentifier, null, null, null,
                createSampler(), true);
        assertEquals("albedo", assetChannel.getName());
        assertEquals(MaterialTextureReferenceKind.ASSET, assetChannel.getReferenceKind());
        assertEquals(textureIdentifier, assetChannel.getAssetIdentifier());
        assertTrue(assetChannel.isRequired());

        MaterialTextureChannel semanticChannel = new MaterialTextureChannel("shadowMap",
                MaterialTextureReferenceKind.FRAME_SEMANTIC, null, null, "shadowMap", null,
                createSampler(), false);
        assertEquals("shadowMap", semanticChannel.getFrameSemantic());

        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, null, null, null, null, createSampler(), true));
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.LOGICAL_RESOURCE, textureIdentifier, null, null, null,
                createSampler(), true));
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, textureIdentifier, null, "semantic", null,
                createSampler(), true));
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel(" ",
                MaterialTextureReferenceKind.FRAME_SEMANTIC, null, null, "shadowMap", null,
                createSampler(), true));
    }

    @Test
    void renderMaterialValidatesBytesChannelsAndPurposes() {
        AssetIdentifier shaderIdentifier = new AssetIdentifier("barrieww", "shader/gbuffer");
        AssetIdentifier textureIdentifier = new AssetIdentifier("barrieww", "texture/stone");
        MaterialTextureChannel channel = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, textureIdentifier, null, null, null,
                createSampler(), true);
        RenderMaterial material = new RenderMaterial(shaderIdentifier, createSchema(),
                new byte[16], List.of(channel),
                Set.of(MaterialPurpose.GEOMETRY_BUFFER), createRenderState(),
                Map.of("hasAlbedo", true));

        assertEquals(AssetType.MATERIAL, material.getAssetType());
        assertEquals(List.of(shaderIdentifier, textureIdentifier), material.getDependencies());
        assertEquals(shaderIdentifier, material.getShaderIdentifier());
        assertEquals(createSchema(), material.getParameterSchema());
        assertArrayEquals(new byte[16], material.getParameterBytes());
        assertEquals(1, material.getTextureChannels().size());
        assertEquals(Set.of(MaterialPurpose.GEOMETRY_BUFFER), material.getSupportedPurposes());
        assertEquals(createRenderState(), material.getRenderState());
        assertEquals(Map.of("hasAlbedo", true), material.getFeatureValues());
        byte[] parameterBytes = material.getParameterBytes();
        parameterBytes[0] = 9;
        assertEquals(0, material.getParameterBytes()[0]);

        assertThrows(IllegalArgumentException.class, () -> new RenderMaterial(shaderIdentifier,
                createSchema(), new byte[8], List.of(channel),
                Set.of(MaterialPurpose.GEOMETRY_BUFFER), createRenderState(), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderMaterial(shaderIdentifier,
                createSchema(), new byte[16], List.of(channel, channel),
                Set.of(MaterialPurpose.GEOMETRY_BUFFER), createRenderState(), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new RenderMaterial(shaderIdentifier,
                createSchema(), new byte[16], List.of(), Set.of(), createRenderState(),
                Map.of()));
    }
}
