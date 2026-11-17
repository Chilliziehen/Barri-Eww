package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetManager;
import BarriEww.Core.Rendering.Assets.AssetSnapshot;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Assets.ShaderAssetContent;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.PipelineAttachmentDescription;
import BarriEww.Core.Rendering.Bindings.PipelineBlendPreset;
import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Unit tests for material selections and their per-pass snapshot. */
class MaterialSelectionTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(9L, 9L, 9L, 0L);
    private static final ResourceHandle m_image_handle =
            new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);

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
        return new RenderMaterial(shaderIdentifier, schema, new byte[16], List.of(),
                Set.of(MaterialPurpose.GEOMETRY_BUFFER),
                new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                        CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                        CommandStreamFrontFace.COUNTER_CLOCKWISE), Map.of());
    }

    private static AssetManager createManager() {
        return new AssetManager(Map.of(), Map.of(), new AbstractExecutorService() {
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
            public boolean awaitTermination(long timeout, TimeUnit unit) {
                return true;
            }
        }, 4, 8, 64, 4);
    }

    private static PipelineDescription createPipeline() {
        BindingLayoutDescription layout = new BindingLayoutDescription(1L, List.of(), 0, Set.of());
        return new PipelineDescription(List.of(
                new ShaderStageProgram(ShaderStage.VERTEX, "main", new byte[] {1}),
                new ShaderStageProgram(ShaderStage.FRAGMENT, "main", new byte[] {2})), 1L, layout,
                1L, new PipelineAttachmentDescription(
                        List.of(CommandStreamImageFormat.R8G8B8A8_UNORM), null, 1),
                new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                        CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                        CommandStreamFrontFace.COUNTER_CLOCKWISE),
                PipelineBlendPreset.DISABLED, CommandStreamPrimitiveTopology.TRIANGLE_LIST);
    }

    private static MaterialSelection createSelection(AssetManager manager, long selectionIdentifier)
            throws Exception {
        AssetIdentifier shaderIdentifier = new AssetIdentifier("barrieww", "shader/gbuffer");
        AssetIdentifier materialIdentifier = new AssetIdentifier("barrieww", "material/stone");
        manager.publishGeneratedAsset(shaderIdentifier, new ShaderAssetContent(List.of(),
                List.of()));
        manager.publishGeneratedAsset(materialIdentifier, createMaterial(shaderIdentifier));
        AssetSnapshot assetSnapshot = manager.snapshot(List.of(materialIdentifier));
        AssetVersionReference materialVersion = new AssetVersionReference(materialIdentifier, 1L);
        MaterialSnapshot materialSnapshot = new MaterialSnapshot(assetSnapshot, materialVersion,
                createMaterial(shaderIdentifier), null);
        ShaderSelection shaderSelection = new ShaderSelection(
                new AssetVersionReference(shaderIdentifier, 1L),
                new ShaderUsageImplementation(MaterialPurpose.GEOMETRY_BUFFER, List.of(
                        new ShaderStageProgram(ShaderStage.VERTEX, "main", new byte[] {1}),
                        new ShaderStageProgram(ShaderStage.FRAGMENT, "main", new byte[] {2})), 1L,
                        new BindingLayoutDescription(1L, List.of(), 0, Set.of()), List.of()),
                Map.of());
        ResourceAccess readAccess = new ResourceAccess(ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.READ, ResourceUsage.SAMPLED, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "albedo");
        return new MaterialSelection(selectionIdentifier, materialSnapshot,
                MaterialPurpose.GEOMETRY_BUFFER, new byte[16], List.of(readAccess),
                shaderSelection, createPipeline());
    }

    @Test
    void selectionValidatesIdentifierPurposeAndParameterBytes() throws Exception {
        AssetManager manager = createManager();
        MaterialSelection selection = createSelection(manager, 5L);

        assertEquals(5L, selection.getSelectionIdentifier());
        assertEquals(MaterialPurpose.GEOMETRY_BUFFER, selection.getPurpose());
        assertEquals(16, selection.getParameterBytes().length);
        assertEquals(Set.of(m_image_handle), selection.getResourceReferences());
        assertEquals(1, selection.getAccessDeclarations().size());

        MaterialSelection template = selection;
        assertThrows(IllegalArgumentException.class, () -> new MaterialSelection(0L,
                template.getSnapshot(), MaterialPurpose.GEOMETRY_BUFFER, new byte[16],
                List.of(), template.getShaderSelection(), template.getPipelineDescription()));
        assertThrows(IllegalArgumentException.class, () -> new MaterialSelection(1L,
                template.getSnapshot(), MaterialPurpose.SHADOW, new byte[16], List.of(),
                template.getShaderSelection(), template.getPipelineDescription()));
        assertThrows(IllegalArgumentException.class, () -> new MaterialSelection(1L,
                template.getSnapshot(), MaterialPurpose.GEOMETRY_BUFFER, new byte[4], List.of(),
                template.getShaderSelection(), template.getPipelineDescription()));
        template.getSnapshot().getAssetSnapshot().close();
        manager.close();
    }

    @Test
    void selectionSnapshotSortsDeduplicatesAndRejectsDuplicateIdentities() throws Exception {
        AssetManager manager = createManager();
        MaterialSelection firstSelection = createSelection(manager, 1L);
        MaterialSelection secondSelection = createSelection(manager, 2L);
        MaterialSelectionKey firstKey = new MaterialSelectionKey(2L, 0,
                MaterialPurpose.GEOMETRY_BUFFER);
        MaterialSelectionKey secondKey = new MaterialSelectionKey(1L, 1,
                MaterialPurpose.GEOMETRY_BUFFER);

        MaterialSelectionSnapshot snapshot = new MaterialSelectionSnapshot(m_execution_identity,
                Map.of(firstKey, firstSelection, secondKey, secondSelection));
        assertEquals(m_execution_identity, snapshot.getExecutionIdentity());
        assertEquals(List.of(secondSelection, firstSelection), snapshot.getSelections());
        assertEquals(firstSelection, snapshot.getSelection(firstKey));
        assertEquals(1, snapshot.getAccessDeclarations().size());

        RenderingOperationException missingSelection = assertThrows(
                RenderingOperationException.class,
                () -> snapshot.getSelection(new MaterialSelectionKey(3L, 0,
                        MaterialPurpose.GEOMETRY_BUFFER)));
        assertEquals(RenderingErrorCode.STALE_HANDLE,
                missingSelection.getFailure().getErrorCode());

        assertThrows(IllegalArgumentException.class, () -> new MaterialSelectionSnapshot(
                m_execution_identity, Map.of(firstKey, firstSelection, secondKey, firstSelection)));
        assertThrows(IllegalArgumentException.class, () -> new MaterialSelectionSnapshot(
                m_execution_identity, Map.of(new MaterialSelectionKey(1L, 0,
                        MaterialPurpose.SHADOW), firstSelection)));

        firstSelection.getSnapshot().getAssetSnapshot().close();
        manager.close();
    }
}
