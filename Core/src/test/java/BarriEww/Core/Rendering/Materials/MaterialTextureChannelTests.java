package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: Immutable values only; no shared state.
 * Pins the reference-kind rules of a material texture channel and its value semantics.
 */
class MaterialTextureChannelTests {
    private static final SamplerDescription m_sampler = new SamplerDescription(
            SamplerFilter.LINEAR, SamplerFilter.LINEAR, SamplerFilter.NEAREST,
            SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, 0.0f,
            4.0f, 0.0f, 1.0f, false, false, CommandStreamCompareOperation.NEVER,
            SamplerBorderColor.TRANSPARENT_BLACK);
    private static final AssetIdentifier m_asset = new AssetIdentifier("test", "albedo");
    private static final ResourceHandle m_handle = new ResourceHandle(1L, 0, 1L,
            BarriEww.Core.Rendering.Foundation.ResourceKind.IMAGE);
    private static final ResourceRange m_range = ResourceRange.createImageRange(1, 0, 1, 0, 1);

    @Test
    void eachReferenceKindExposesItsOwnReference() {
        MaterialTextureChannel assetChannel = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, true);
        assertEquals(MaterialTextureReferenceKind.ASSET, assetChannel.getReferenceKind());
        assertEquals(m_asset, assetChannel.getAssetIdentifier());
        assertTrue(assetChannel.isRequired());

        MaterialTextureChannel resourceChannel = new MaterialTextureChannel("normal",
                MaterialTextureReferenceKind.LOGICAL_RESOURCE, null, m_handle, null, m_range,
                m_sampler, false);
        assertEquals(m_handle, resourceChannel.getResourceHandle());
        assertEquals(m_range, resourceChannel.getRange());

        MaterialTextureChannel semanticChannel = new MaterialTextureChannel("depth",
                MaterialTextureReferenceKind.FRAME_SEMANTIC, null, null, "scene.depth", null,
                m_sampler, false);
        assertEquals("scene.depth", semanticChannel.getFrameSemantic());
    }

    @Test
    void channelsCompareByEveryField() {
        MaterialTextureChannel first = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, true);
        MaterialTextureChannel same = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, true);
        MaterialTextureChannel otherName = new MaterialTextureChannel("normal",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, true);
        MaterialTextureChannel optional = new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, false);

        assertEquals(first, first);
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, otherName);
        assertNotEquals(first, optional);
        assertNotEquals(first, null);
        assertTrue(first.toString().contains("albedo"));
    }

    @Test
    void inconsistentReferencesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel(" ",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, m_sampler, true));
        /* Exactly one reference must be set. */
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, null, null, null, null, m_sampler, true));
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, m_handle, null, null, m_sampler,
                true));
        /* The reference must match the declared kind. */
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.LOGICAL_RESOURCE, m_asset, null, null, m_range,
                m_sampler, true));
        /* Logical resources need an explicit range. */
        assertThrows(IllegalArgumentException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.LOGICAL_RESOURCE, null, m_handle, null, null,
                m_sampler, true));
        assertThrows(NullPointerException.class, () -> new MaterialTextureChannel("albedo",
                MaterialTextureReferenceKind.ASSET, m_asset, null, null, null, null, true));
    }
}
