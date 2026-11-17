package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Assets.ShaderAssetContent;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for material instances, object overrides and material snapshots. */
class MaterialSnapshotTests {

    private static SamplerDescription createSampler() {
        return new SamplerDescription(SamplerFilter.LINEAR, SamplerFilter.LINEAR,
                SamplerFilter.NEAREST, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT,
                SamplerAddressMode.REPEAT, 0.0f, 4.0f, 0.0f, 1.0f, false, false,
                CommandStreamCompareOperation.LESS, SamplerBorderColor.OPAQUE_BLACK);
    }

    private static RenderMaterial createMaterial(AssetIdentifier shaderIdentifier) {
        MaterialParameterSchema schema = new MaterialParameterSchema(1L, 16, List.of(
                new MaterialParameterDefinition("tint", MaterialParameterType.FLOAT_VECTOR_FOUR, 1,
                        0, 16)));
        MaterialTextureChannel channel = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.FRAME_SEMANTIC, null, null, "albedo", null,
                createSampler(), true);
        return new RenderMaterial(shaderIdentifier, schema, new byte[16], List.of(channel),
                Set.of(MaterialPurpose.GEOMETRY_BUFFER),
                new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                        CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                        CommandStreamFrontFace.COUNTER_CLOCKWISE), Map.of());
    }

    private static AssetManager createManager() {
        return new AssetManager(Map.of(), Map.of(), new java.util.concurrent.AbstractExecutorService() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }

            @Override
            public void shutdown() {
            }

            @Override
            public List<Runnable> shutdownNow() {
                return List.of();
            }

            @Override
            public boolean isShutdown() {
                return false;
            }

            @Override
            public boolean isTerminated() {
                return false;
            }

            @Override
            public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) {
                return true;
            }
        }, 4, 8, 64, 4);
    }

    private static AssetSnapshot createAssetSnapshot(AssetManager manager)
            throws Exception {
        AssetIdentifier shaderIdentifier = new AssetIdentifier("barrieww", "shader/gbuffer");
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/stone");
        manager.publishGeneratedAsset(shaderIdentifier, new ShaderAssetContent(List.of(),
                List.of()));
        manager.publishGeneratedAsset(materialIdentifier, createMaterial(shaderIdentifier));
        return manager.snapshot(List.of(materialIdentifier));
    }

    @Test
    void instanceValidatesVersionAndCopiesOverrides() {
        AssetIdentifier baseMaterial = new AssetIdentifier("barrieww", "material/stone");
        byte[] tintBytes = new byte[16];
        tintBytes[0] = 5;
        MaterialInstance instance = new MaterialInstance(baseMaterial, 2L,
                Map.of("tint", tintBytes), Map.of());

        tintBytes[0] = 9;
        byte[] returnedBytes = instance.getParameterOverrides().get("tint");
        returnedBytes[1] = 9;

        assertEquals(baseMaterial, instance.getBaseMaterial());
        assertEquals(2L, instance.getInstanceVersion());
        assertEquals(5, instance.getParameterOverrides().get("tint")[0]);
        assertEquals(0, instance.getParameterOverrides().get("tint")[1]);
        assertTrue(instance.getTextureOverrides().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new MaterialInstance(baseMaterial, 0L,
                Map.of(), Map.of()));
    }

    @Test
    void objectOverridesValidateIdentityAndCopyBytes() {
        byte[] bytes = new byte[] {1, 2};
        MaterialObjectOverrides overrides = new MaterialObjectOverrides(7L, 3L,
                Map.of("tint", bytes));
        bytes[0] = 9;

        assertEquals(7L, overrides.getObjectIdentifier());
        assertEquals(3L, overrides.getOverrideVersion());
        assertEquals(1, overrides.getParameterOverrides().get("tint")[0]);
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialObjectOverrides(-1L, 1L, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialObjectOverrides(1L, 0L, Map.of()));
    }

    @Test
    void materialSnapshotRejectsOverridesOutsideTheSchema() throws Exception {
        AssetManager manager = createManager();
        AssetSnapshot assetSnapshot = createAssetSnapshot(manager);
        AssetIdentifier shaderIdentifier = new AssetIdentifier("barrieww", "shader/gbuffer");
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/stone");
        RenderMaterial material = createMaterial(shaderIdentifier);
        AssetVersionReference materialVersion = new AssetVersionReference(materialIdentifier, 1L);

        MaterialInstance validInstance = new MaterialInstance(materialIdentifier, 1L,
                Map.of("tint", new byte[16]), Map.of("albedo",
                        new MaterialTextureChannel("albedo",
                                MaterialTextureReferenceKind.FRAME_SEMANTIC, null, null, "albedo2",
                                null, createSampler(), true)));
        MaterialSnapshot snapshot = new MaterialSnapshot(assetSnapshot, materialVersion, material,
                validInstance);
        assertEquals(assetSnapshot, snapshot.getAssetSnapshot());
        assertEquals(materialVersion, snapshot.getMaterialVersion());
        assertEquals(material, snapshot.getMaterial());
        assertEquals(validInstance, snapshot.getInstance());

        MaterialSnapshot withoutInstance = new MaterialSnapshot(assetSnapshot, materialVersion,
                material, null);
        assertNull(withoutInstance.getInstance());

        MaterialInstance wrongSizeInstance = new MaterialInstance(materialIdentifier, 1L,
                Map.of("tint", new byte[4]), Map.of());
        assertThrows(IllegalArgumentException.class, () -> new MaterialSnapshot(assetSnapshot,
                materialVersion, material, wrongSizeInstance));

        MaterialInstance unknownParameterInstance = new MaterialInstance(materialIdentifier, 1L,
                Map.of("unknown", new byte[16]), Map.of());
        assertThrows(IllegalArgumentException.class, () -> new MaterialSnapshot(assetSnapshot,
                materialVersion, material, unknownParameterInstance));

        MaterialInstance unknownChannelInstance = new MaterialInstance(materialIdentifier, 1L,
                Map.of(), Map.of("missing", validInstance.getTextureOverrides().get("albedo")));
        assertThrows(IllegalArgumentException.class, () -> new MaterialSnapshot(assetSnapshot,
                materialVersion, material, unknownChannelInstance));
        assetSnapshot.close();
        manager.close();
    }
}
