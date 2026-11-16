package BarriEww.Core.Rendering.Materials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for material vocabulary values and selection keys. */
class MaterialVocabularyTests {

    @Test
    void vocabularyCoversEveryDocumentedValue() {
        assertEquals(6, MaterialPurpose.values().length);
        assertEquals(3, MaterialClassification.values().length);
        assertEquals(7, MaterialParameterType.values().length);
        assertEquals(3, MaterialTextureReferenceKind.values().length);
        assertEquals(MaterialPurpose.SHADOW, MaterialPurpose.valueOf("SHADOW"));
        assertEquals(MaterialClassification.ALPHA_TESTED,
                MaterialClassification.valueOf("ALPHA_TESTED"));
        assertEquals(MaterialParameterType.FLOAT_MATRIX_FOUR,
                MaterialParameterType.valueOf("FLOAT_MATRIX_FOUR"));
        assertEquals(MaterialTextureReferenceKind.FRAME_SEMANTIC,
                MaterialTextureReferenceKind.valueOf("FRAME_SEMANTIC"));
    }

    @Test
    void selectionKeyExposesIdentityAndValidatesFields() {
        MaterialSelectionKey selectionKey = new MaterialSelectionKey(7L, 2,
                MaterialPurpose.GEOMETRY_BUFFER);

        assertEquals(7L, selectionKey.getObjectIdentifier());
        assertEquals(2, selectionKey.getMaterialSlotIndex());
        assertEquals(MaterialPurpose.GEOMETRY_BUFFER, selectionKey.getPurpose());
        assertTrue(selectionKey.toString().contains("purpose=GEOMETRY_BUFFER"));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialSelectionKey(-1L, 0, MaterialPurpose.SHADOW));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialSelectionKey(1L, -1, MaterialPurpose.SHADOW));
        assertThrows(NullPointerException.class,
                () -> new MaterialSelectionKey(1L, 0, null));
        assertEquals(new MaterialSelectionKey(0L, 0, MaterialPurpose.FULLSCREEN),
                new MaterialSelectionKey(0L, 0, MaterialPurpose.FULLSCREEN));
    }

    @Test
    void selectionKeysSortByObjectSlotAndPurpose() {
        List<MaterialSelectionKey> selectionKeys = new ArrayList<>(List.of(
                new MaterialSelectionKey(2L, 0, MaterialPurpose.SHADOW),
                new MaterialSelectionKey(1L, 1, MaterialPurpose.FORWARD),
                new MaterialSelectionKey(1L, 0, MaterialPurpose.GEOMETRY_BUFFER)));
        selectionKeys.sort(MaterialSelectionKey::compareTo);

        assertEquals(List.of(new MaterialSelectionKey(1L, 0, MaterialPurpose.GEOMETRY_BUFFER),
                        new MaterialSelectionKey(1L, 1, MaterialPurpose.FORWARD),
                        new MaterialSelectionKey(2L, 0, MaterialPurpose.SHADOW)),
                selectionKeys);
        MaterialSelectionKey firstKey = new MaterialSelectionKey(1L, 0, MaterialPurpose.SHADOW);
        assertEquals(0, firstKey.compareTo(new MaterialSelectionKey(1L, 0,
                MaterialPurpose.SHADOW)));
        assertEquals(firstKey.hashCode(), new MaterialSelectionKey(1L, 0,
                MaterialPurpose.SHADOW).hashCode());
        assertNotEquals(firstKey, new MaterialSelectionKey(1L, 0, MaterialPurpose.FORWARD));
        assertFalse(firstKey.equals(null));
    }
}
