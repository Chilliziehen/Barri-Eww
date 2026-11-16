package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetType;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Assets.ShaderAssetContent;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for shader usage implementations, selections and shader asset content. */
class ShaderSelectionTests {

    private static BindingLayoutDescription createLayout(long interfaceVersion) {
        return new BindingLayoutDescription(interfaceVersion, List.of(), 0, Set.of());
    }

    private static ShaderStageProgram createProgram(ShaderStage stage) {
        return new ShaderStageProgram(stage, "main", new byte[] {1, 2, 3});
    }

    private static ShaderUsageImplementation createGraphicsImplementation(
            BindingLayoutDescription layout) {
        return new ShaderUsageImplementation(MaterialPurpose.GEOMETRY_BUFFER,
                List.of(createProgram(ShaderStage.VERTEX), createProgram(ShaderStage.FRAGMENT)),
                layout.getInterfaceVersion(), layout,
                List.of(new ShaderResourceRequirement("albedo", AccessMode.READ,
                        ResourceUsage.SAMPLED, false)));
    }

    @Test
    void resourceRequirementValidatesChannelAndExposesFields() {
        ShaderResourceRequirement requirement = new ShaderResourceRequirement("albedo",
                AccessMode.READ_WRITE, ResourceUsage.STORAGE, true);
        assertEquals("albedo", requirement.getChannelName());
        assertEquals(AccessMode.READ_WRITE, requirement.getAccessMode());
        assertEquals(ResourceUsage.STORAGE, requirement.getUsage());
        assertTrue(requirement.isOptional());
        assertEquals(requirement, new ShaderResourceRequirement("albedo", AccessMode.READ_WRITE,
                ResourceUsage.STORAGE, true));
        assertEquals(requirement.hashCode(), new ShaderResourceRequirement("albedo",
                AccessMode.READ_WRITE, ResourceUsage.STORAGE, true).hashCode());
        assertTrue(requirement.toString().contains("optional=true"));
        assertThrows(IllegalArgumentException.class,
                () -> new ShaderResourceRequirement(" ", AccessMode.READ,
                        ResourceUsage.SAMPLED, false));
    }

    @Test
    void usageImplementationChecksStagesAndInterfaceVersion() {
        BindingLayoutDescription layout = createLayout(1L);
        ShaderUsageImplementation implementation = createGraphicsImplementation(layout);

        assertEquals(MaterialPurpose.GEOMETRY_BUFFER, implementation.getPurpose());
        assertEquals(2, implementation.getStagePrograms().size());
        assertEquals(1L, implementation.getInterfaceVersion());
        assertEquals(layout, implementation.getBindingLayout());
        assertEquals(1, implementation.getResourceRequirements().size());

        assertThrows(IllegalArgumentException.class, () -> new ShaderUsageImplementation(
                MaterialPurpose.GEOMETRY_BUFFER, List.of(createProgram(ShaderStage.VERTEX)),
                2L, layout, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ShaderUsageImplementation(
                MaterialPurpose.COMPUTE, List.of(createProgram(ShaderStage.VERTEX)),
                1L, layout, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ShaderUsageImplementation(
                MaterialPurpose.GEOMETRY_BUFFER, List.of(createProgram(ShaderStage.VERTEX),
                        createProgram(ShaderStage.VERTEX)), 1L, layout, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ShaderUsageImplementation(
                MaterialPurpose.GEOMETRY_BUFFER, List.of(createProgram(ShaderStage.COMPUTE)),
                1L, layout, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ShaderUsageImplementation(
                MaterialPurpose.COMPUTE, List.of(createProgram(ShaderStage.COMPUTE)), 0L,
                layout, List.of()));

        ShaderUsageImplementation computeImplementation = new ShaderUsageImplementation(
                MaterialPurpose.COMPUTE, List.of(createProgram(ShaderStage.COMPUTE)), 1L, layout,
                List.of());
        assertEquals(MaterialPurpose.COMPUTE, computeImplementation.getPurpose());
    }

    @Test
    void shaderAssetContentRejectsDuplicatePurposesAndReportsType() {
        BindingLayoutDescription layout = createLayout(1L);
        ShaderUsageImplementation implementation = createGraphicsImplementation(layout);
        AssetIdentifier dependencyIdentifier = new AssetIdentifier("barrieww", "shader/include");
        ShaderAssetContent content = new ShaderAssetContent(List.of(implementation),
                List.of(dependencyIdentifier));

        assertEquals(AssetType.SHADER, content.getAssetType());
        assertEquals(List.of(dependencyIdentifier), content.getDependencies());
        assertEquals(1, content.getImplementations().size());

        assertThrows(IllegalArgumentException.class, () -> new ShaderAssetContent(
                List.of(implementation, createGraphicsImplementation(layout)), List.of()));
    }

    @Test
    void shaderSelectionKeepsExactVersionAndFeatures() {
        BindingLayoutDescription layout = createLayout(1L);
        AssetVersionReference shaderVersion = new AssetVersionReference(
                new AssetIdentifier("barrieww", "shader/gbuffer"), 3L);
        ShaderUsageImplementation implementation = createGraphicsImplementation(layout);
        ShaderSelection selection = new ShaderSelection(shaderVersion, implementation,
                Map.of("hasNormalMap", true));

        assertEquals(shaderVersion, selection.getShaderVersion());
        assertEquals(implementation, selection.getImplementation());
        assertEquals(Map.of("hasNormalMap", true), selection.getFeatureValues());
        assertThrows(UnsupportedOperationException.class,
                () -> selection.getFeatureValues().put("x", true));
    }
}
