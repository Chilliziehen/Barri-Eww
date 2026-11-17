package BarriEww.Core.Rendering.Resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.PipelineAttachmentDescription;
import BarriEww.Core.Rendering.Bindings.PipelineBlendPreset;
import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Materials.MaterialRepresentationRequest;
import BarriEww.Core.Rendering.Materials.MaterialPurpose;
import BarriEww.Core.Rendering.Materials.MaterialRenderState;
import BarriEww.Core.Rendering.Materials.MaterialClassification;
import BarriEww.Core.Rendering.Materials.ShaderSelection;
import BarriEww.Core.Rendering.Materials.ShaderStageProgram;
import BarriEww.Core.Rendering.Materials.ShaderUsageImplementation;
import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for the resource request value layer and batch validation. */
class ResourceRequestBatchTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(121L, 1L, 1L, 0L);
    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(121L, 0, 1L, ResourceKind.BUFFER);

    private static ResourceRequestEntry createEntry() {
        return new ResourceRequestEntry(m_buffer_handle, 1L, 1L,
                new BufferResourceDescription(ResourceOwnership.TRANSIENT, 64L, 16L,
                        CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                        Set.of(ResourceUsage.TRANSFER_DESTINATION)),
                List.of(ResourceRange.createBufferRange(0L, 64L)), List.of(), 0L);
    }

    private static MaterialRepresentationRequest createMaterialRequest(ResourceHandle handle) {
        BindingLayoutDescription layout = new BindingLayoutDescription(1L, List.of(), 0, Set.of());
        PipelineDescription pipeline = new PipelineDescription(List.of(
                new ShaderStageProgram(ShaderStage.VERTEX, "main", new byte[] {1}),
                new ShaderStageProgram(ShaderStage.FRAGMENT, "main", new byte[] {2})), 1L, layout,
                1L, new PipelineAttachmentDescription(
                        List.of(CommandStreamImageFormat.R8G8B8A8_UNORM), null, 1),
                new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                        CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                        CommandStreamFrontFace.COUNTER_CLOCKWISE),
                PipelineBlendPreset.DISABLED, CommandStreamPrimitiveTopology.TRIANGLE_LIST);
        ShaderSelection shaderSelection = new ShaderSelection(
                new AssetVersionReference(new AssetIdentifier("barrieww", "shader/test"), 1L),
                new ShaderUsageImplementation(MaterialPurpose.GEOMETRY_BUFFER, List.of(
                        new ShaderStageProgram(ShaderStage.VERTEX, "main", new byte[] {1}),
                        new ShaderStageProgram(ShaderStage.FRAGMENT, "main", new byte[] {2})), 1L,
                        layout, List.of()),
                Map.of());
        return new MaterialRepresentationRequest(1L,
                new AssetVersionReference(new AssetIdentifier("barrieww", "material/test"), 1L),
                shaderSelection, handle, ResourceRange.createBufferRange(0L, 16L), List.of(),
                layout, pipeline);
    }

    @Test
    void batchValidatesDuplicateEntriesUploadTargetsAndParameterLeaves() {
        ResourceRequestBatch batch = new ResourceRequestBatch(m_execution_identity,
                List.of(createEntry()), List.of(new ResourceUpload(1L, m_buffer_handle,
                        ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                        new byte[] {1}, 0L, 0L, 9L)),
                List.of(createMaterialRequest(m_buffer_handle)));

        assertEquals(m_execution_identity, batch.getExecutionIdentity());
        assertEquals(1, batch.getEntries().size());
        assertEquals(1, batch.getUploads().size());
        assertEquals(1, batch.getMaterialRequests().size());
        assertTrue(batch.containsEntry(m_buffer_handle));
        assertFalse(batch.containsEntry(new ResourceHandle(121L, 1, 1L, ResourceKind.BUFFER)));

        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestBatch(
                m_execution_identity, List.of(createEntry(), createEntry()), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestBatch(
                m_execution_identity, List.of(), List.of(new ResourceUpload(1L, m_buffer_handle,
                        ResourceRange.createBufferRange(0L, 4L), ResourceUploadKind.BUFFER_COPY,
                        new byte[] {1}, 0L, 0L, 9L)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ResourceRequestBatch(
                m_execution_identity, List.of(),
                List.of(), List.of(createMaterialRequest(m_buffer_handle))));
    }

    @Test
    void materialRequestValidatesParameterKindAndLayoutIdentity() {
        MaterialRepresentationRequest request = createMaterialRequest(m_buffer_handle);
        assertEquals(1L, request.getSelectionIdentifier());
        assertEquals(m_buffer_handle, request.getParameterHandle());
        assertEquals(ResourceRange.createBufferRange(0L, 16L), request.getParameterRange());
        assertTrue(request.getTextureBindings().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> createMaterialRequest(
                new ResourceHandle(121L, 1, 1L, ResourceKind.IMAGE)));
        assertThrows(IllegalArgumentException.class, () -> new MaterialRepresentationRequest(0L,
                request.getMaterialVersion(), request.getShaderSelection(), m_buffer_handle,
                request.getParameterRange(), List.of(), request.getBindingLayout(),
                request.getPipelineDescription()));
    }
}
