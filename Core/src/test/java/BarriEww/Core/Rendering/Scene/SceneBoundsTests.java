package BarriEww.Core.Rendering.Scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import BarriEww.Core.Rendering.Assets.AssetType;
import BarriEww.Core.Rendering.Assets.MeshAssetContent;
import BarriEww.Core.Rendering.Assets.MeshPart;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for scene matrix and bounds values plus mesh content validation. */
class SceneBoundsTests {

    @Test
    void identityMatrixKeepsPointsAndRejectsInvalidValues() {
        MatrixFourByFour identity = MatrixFourByFour.createIdentity();

        float[] transformedPoint = identity.transformPoint(1.5f, -2.0f, 3.0f);
        assertEquals(1.5f, transformedPoint[0], 0.0f);
        assertEquals(-2.0f, transformedPoint[1], 0.0f);
        assertEquals(3.0f, transformedPoint[2], 0.0f);
        assertEquals(16, identity.getValues().length);
        assertThrows(IllegalArgumentException.class,
                () -> new MatrixFourByFour(new float[15]));
        assertThrows(IllegalArgumentException.class, () -> new MatrixFourByFour(new float[] {
            1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f,
            0.0f, 0.0f, Float.NaN}));
        assertThrows(IllegalArgumentException.class, () -> new MatrixFourByFour(new float[16])
                .transformPoint(1.0f, 1.0f, 1.0f));
    }

    @Test
    void translationMovesPointsWithoutChangingOthers() {
        MatrixFourByFour translated = MatrixFourByFour.createIdentity()
                .withTranslation(2.0f, 3.0f, 4.0f);
        float[] transformedPoint = translated.transformPoint(0.0f, 0.0f, 0.0f);

        assertEquals(2.0f, transformedPoint[0], 0.0f);
        assertEquals(3.0f, transformedPoint[1], 0.0f);
        assertEquals(4.0f, transformedPoint[2], 0.0f);
    }

    @Test
    void boundsIntersectInclusiveAndRejectInvertedBoxes() {
        AxisAlignedBounds unitBounds = new AxisAlignedBounds(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f);
        AxisAlignedBounds touchingBounds = new AxisAlignedBounds(1.0f, 0.0f, 0.0f, 2.0f, 1.0f,
                1.0f);
        AxisAlignedBounds apartBounds = new AxisAlignedBounds(2.0f, 0.0f, 0.0f, 3.0f, 1.0f, 1.0f);

        assertTrue(unitBounds.intersects(touchingBounds));
        assertFalse(unitBounds.intersects(apartBounds));
        assertEquals(0.0f, unitBounds.getMinimumX(), 0.0f);
        assertEquals(1.0f, unitBounds.getMaximumZ(), 0.0f);
        assertTrue(unitBounds.toString().contains("min="));
        assertThrows(IllegalArgumentException.class,
                () -> new AxisAlignedBounds(1.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f));
        assertThrows(IllegalArgumentException.class,
                () -> new AxisAlignedBounds(0.0f, 0.0f, 0.0f, Float.NaN, 1.0f, 1.0f));
    }

    @Test
    void transformedBoundsUseAllEightCorners() {
        AxisAlignedBounds unitBounds = new AxisAlignedBounds(-1.0f, -1.0f, -1.0f, 1.0f, 1.0f,
                1.0f);
        MatrixFourByFour translation = MatrixFourByFour.createIdentity()
                .withTranslation(10.0f, 0.0f, 0.0f);
        AxisAlignedBounds transformedBounds = unitBounds.transform(translation);

        assertEquals(9.0f, transformedBounds.getMinimumX(), 0.0f);
        assertEquals(11.0f, transformedBounds.getMaximumX(), 0.0f);
        assertEquals(-1.0f, transformedBounds.getMinimumY(), 0.0f);
        assertEquals(1.0f, transformedBounds.getMaximumY(), 0.0f);
    }

    @Test
    void meshContentValidatesStridePartsAndLayout() {
        AssetIdentifier materialSlot = new AssetIdentifier("barrieww", "material/stone");
        AxisAlignedBounds localBounds = new AxisAlignedBounds(-1.0f, -1.0f, -1.0f, 1.0f, 1.0f,
                1.0f);
        byte[] vertexBytes = new byte[48];
        byte[] indexBytes = new byte[Integer.BYTES * 6];
        MeshAssetContent meshContent = new MeshAssetContent(vertexBytes, indexBytes, 48,
                List.of(materialSlot), List.of(new MeshPart(0L, 6L, 0)), localBounds, 1L);

        assertEquals(AssetType.MESH, meshContent.getAssetType());
        assertEquals(List.of(materialSlot), meshContent.getDependencies());
        assertEquals(48, meshContent.getVertexStrideBytes());
        assertEquals(1, meshContent.getParts().size());
        assertEquals(localBounds, meshContent.getLocalBounds());
        assertEquals(1L, meshContent.getGeometryLayoutIdentifier());
        byte[] returnedVertexBytes = meshContent.getVertexBytes();
        returnedVertexBytes[0] = 9;
        assertEquals(0, meshContent.getVertexBytes()[0]);

        assertThrows(IllegalArgumentException.class, () -> new MeshAssetContent(new byte[47],
                indexBytes, 48, List.of(materialSlot), List.of(), localBounds, 1L));
        assertThrows(IllegalArgumentException.class, () -> new MeshAssetContent(vertexBytes,
                indexBytes, 0, List.of(materialSlot), List.of(), localBounds, 1L));
        assertThrows(IllegalArgumentException.class, () -> new MeshAssetContent(vertexBytes,
                indexBytes, 48, List.of(materialSlot), List.of(), localBounds, 0L));
        assertThrows(IllegalArgumentException.class, () -> new MeshAssetContent(vertexBytes,
                indexBytes, 48, List.of(materialSlot), List.of(new MeshPart(4L, 6L, 0)),
                localBounds, 1L));
        assertThrows(IllegalArgumentException.class, () -> new MeshAssetContent(vertexBytes,
                indexBytes, 48, List.of(materialSlot), List.of(new MeshPart(0L, 6L, 3)),
                localBounds, 1L));
    }
}
