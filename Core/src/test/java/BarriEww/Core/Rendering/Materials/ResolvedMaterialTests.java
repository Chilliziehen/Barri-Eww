package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetVersionReference;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Resources.ResolvedResourceReference;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for resolved material and texture binding values. */
class ResolvedMaterialTests {

    private static final ResourceHandle m_parameter_handle =
            new ResourceHandle(231L, 0, 1L, ResourceKind.BUFFER);
    private static final ResourceHandle m_texture_handle =
            new ResourceHandle(231L, 1, 1L, ResourceKind.IMAGE);

    private static ResolvedTextureBinding createBinding() {
        return new ResolvedTextureBinding("albedo", 0,
                new ResolvedResourceReference(m_texture_handle, 2L, 55L), 9L);
    }

    @Test
    void textureBindingValidatesSamplerAndIndex() {
        ResolvedTextureBinding binding = createBinding();
        assertEquals("albedo", binding.getChannelName());
        assertEquals(0, binding.getElementIndex());
        assertEquals(m_texture_handle, binding.getResourceReference().getResourceHandle());
        assertEquals(9L, binding.getSamplerIdentifier());
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedTextureBinding(" ", 0,
                        new ResolvedResourceReference(m_texture_handle, 1L, 1L), 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedTextureBinding("albedo", -1,
                        new ResolvedResourceReference(m_texture_handle, 1L, 1L), 1L));
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedTextureBinding("albedo", 0,
                        new ResolvedResourceReference(m_texture_handle, 1L, 1L), 0L));
    }

    @Test
    void resolvedMaterialKeepsVersionsAndIdentities() {
        ResolvedMaterial resolvedMaterial = new ResolvedMaterial(5L, 3,
                new AssetVersionReference(new AssetIdentifier("barrieww", "material/test"), 2L),
                7L, 4L, new ResolvedResourceReference(m_parameter_handle, 1L, 66L),
                List.of(createBinding()), 71L, 72L);

        assertEquals(5L, resolvedMaterial.getSelectionIdentifier());
        assertEquals(3, resolvedMaterial.getMaterialBindingIndex());
        assertEquals(7L, resolvedMaterial.getShaderContentVersion());
        assertEquals(4L, resolvedMaterial.getInterfaceVersion());
        assertEquals(66L, resolvedMaterial.getParameterReference().getNativeIdentifier());
        assertEquals(1, resolvedMaterial.getTextureBindings().size());
        assertEquals(71L, resolvedMaterial.getBindingPlanIdentifier());
        assertEquals(72L, resolvedMaterial.getPipelineIdentifier());

        assertThrows(IllegalArgumentException.class, () -> new ResolvedMaterial(0L, 0,
                resolvedMaterial.getMaterialVersion(), 1L, 1L,
                resolvedMaterial.getParameterReference(), List.of(), 1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new ResolvedMaterial(1L, -1,
                resolvedMaterial.getMaterialVersion(), 1L, 1L,
                resolvedMaterial.getParameterReference(), List.of(), 1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new ResolvedMaterial(1L, 0,
                resolvedMaterial.getMaterialVersion(), 0L, 1L,
                resolvedMaterial.getParameterReference(), List.of(), 1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new ResolvedMaterial(1L, 0,
                resolvedMaterial.getMaterialVersion(), 1L, 1L,
                resolvedMaterial.getParameterReference(), List.of(), 0L, 1L));
    }
}
