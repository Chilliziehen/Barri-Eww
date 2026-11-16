package BarriEww.Core.Rendering.Assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for asset identity and version references. */
class AssetIdentityTests {

    @Test
    void identifierKeepsNamespaceAndValueVerbatim() {
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "texture/stone");

        assertEquals("barrieww", assetIdentifier.getNamespace());
        assertEquals("texture/stone", assetIdentifier.getValue());
        assertEquals(assetIdentifier, new AssetIdentifier("barrieww", "texture/stone"));
        assertEquals(assetIdentifier.hashCode(),
                new AssetIdentifier("barrieww", "texture/stone").hashCode());
        assertNotEquals(assetIdentifier, new AssetIdentifier("barrieww", "texture/dirt"));
        assertFalse(assetIdentifier.equals(null));
        assertTrue(assetIdentifier.toString().contains("barrieww:texture/stone"));
        assertThrows(IllegalArgumentException.class, () -> new AssetIdentifier(" ", "value"));
        assertThrows(IllegalArgumentException.class, () -> new AssetIdentifier("ns", " "));
        assertThrows(IllegalArgumentException.class,
                () -> new AssetIdentifier("n".repeat(300), "value"));
    }

    @Test
    void vocabularyCoversEveryDocumentedValue() {
        assertEquals(4, AssetType.values().length);
        assertEquals(8, AssetLoadState.values().length);
        assertEquals(AssetType.SHADER, AssetType.valueOf("SHADER"));
        assertEquals(AssetLoadState.WAITING_DEPENDENCIES,
                AssetLoadState.valueOf("WAITING_DEPENDENCIES"));
    }

    @Test
    void versionReferenceRequiresPositiveVersion() {
        AssetIdentifier assetIdentifier = new AssetIdentifier("barrieww", "material/oak");
        AssetVersionReference versionReference = new AssetVersionReference(assetIdentifier, 3L);

        assertEquals(assetIdentifier, versionReference.getAssetIdentifier());
        assertEquals(3L, versionReference.getContentVersion());
        assertEquals(versionReference, new AssetVersionReference(assetIdentifier, 3L));
        assertNotEquals(versionReference, new AssetVersionReference(assetIdentifier, 4L));
        assertTrue(versionReference.toString().contains("content=3"));
        assertThrows(IllegalArgumentException.class,
                () -> new AssetVersionReference(assetIdentifier, 0L));
        assertThrows(NullPointerException.class,
                () -> new AssetVersionReference(null, 1L));
    }
}
