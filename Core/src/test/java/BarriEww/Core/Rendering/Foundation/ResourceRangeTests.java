package BarriEww.Core.Rendering.Foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for buffer and image range algebra, cross-checked against a naive oracle. */
class ResourceRangeTests {

    private static Set<Long> bufferCoordinates(ResourceRange range) {
        Set<Long> coordinates = new HashSet<>();
        for (long byteIndex = range.getByteOffset();
             byteIndex < range.getByteOffset() + range.getByteCount(); byteIndex++) {
            coordinates.add(byteIndex);
        }
        return coordinates;
    }

    private static Set<String> imageCoordinates(ResourceRange range) {
        Set<String> coordinates = new HashSet<>();
        for (int aspectMask = 1; aspectMask <= ImageAspect.STENCIL.getAspectMask();
             aspectMask++) {
            if ((range.getAspectMask() & aspectMask) == 0) {
                continue;
            }
            for (int mipLevel = range.getBaseMipLevel();
                 mipLevel < range.getBaseMipLevel() + range.getMipLevelCount(); mipLevel++) {
                for (int arrayLayer = range.getBaseArrayLayer();
                     arrayLayer < range.getBaseArrayLayer() + range.getArrayLayerCount();
                     arrayLayer++) {
                    coordinates.add("aspect" + aspectMask + "/mip" + mipLevel + "/layer"
                            + arrayLayer);
                }
            }
        }
        return coordinates;
    }

    @Test
    void bufferRangeIntersectionMatchesElementOracle() {
        ResourceRange[] ranges = {
            ResourceRange.createBufferRange(0L, 4L),
            ResourceRange.createBufferRange(2L, 4L),
            ResourceRange.createBufferRange(4L, 4L),
            ResourceRange.createBufferRange(10L, 2L),
        };
        for (ResourceRange leftRange : ranges) {
            for (ResourceRange rightRange : ranges) {
                Set<Long> leftCoordinates = bufferCoordinates(leftRange);
                leftCoordinates.retainAll(bufferCoordinates(rightRange));
                Optional<ResourceRange> intersection = leftRange.intersection(rightRange);
                if (leftCoordinates.isEmpty()) {
                    assertTrue(intersection.isEmpty());
                } else {
                    assertTrue(intersection.isPresent());
                    assertEquals(leftCoordinates, bufferCoordinates(intersection.get()));
                }
            }
        }
    }

    @Test
    void bufferRangeSubtractionMatchesElementOracle() {
        ResourceRange[] ranges = {
            ResourceRange.createBufferRange(0L, 8L),
            ResourceRange.createBufferRange(2L, 3L),
            ResourceRange.createBufferRange(8L, 4L),
        };
        for (ResourceRange leftRange : ranges) {
            for (ResourceRange rightRange : ranges) {
                Set<Long> expectedCoordinates = bufferCoordinates(leftRange);
                expectedCoordinates.removeAll(bufferCoordinates(rightRange));
                Set<Long> actualCoordinates = new HashSet<>();
                for (ResourceRange remainder : leftRange.subtract(rightRange)) {
                    actualCoordinates.addAll(bufferCoordinates(remainder));
                }
                assertEquals(expectedCoordinates, actualCoordinates);
            }
        }
    }

    @Test
    void imageRangeSubtractionNeverFillsHoles() {
        ResourceRange wholeDepth = ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(),
                0, 3, 0, 2);
        ResourceRange middleMip = ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(),
                1, 1, 0, 1);

        List<ResourceRange> remainders = new ArrayList<>(wholeDepth.subtract(middleMip));
        assertEquals(3, remainders.size());

        Set<String> expectedCoordinates = imageCoordinates(wholeDepth);
        expectedCoordinates.removeAll(imageCoordinates(middleMip));
        Set<String> actualCoordinates = new HashSet<>();
        for (ResourceRange remainder : remainders) {
            actualCoordinates.addAll(imageCoordinates(remainder));
        }
        assertEquals(expectedCoordinates, actualCoordinates);
    }

    @Test
    void imageRangeSubtractionSplitsAspectsSeparately() {
        ResourceRange depthAndStencil = ResourceRange.createImageRange(
                ImageAspect.DEPTH.getAspectMask() | ImageAspect.STENCIL.getAspectMask(), 0, 1, 0, 1);
        ResourceRange depthOnly = ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(),
                0, 1, 0, 1);

        List<ResourceRange> remainders = depthAndStencil.subtract(depthOnly);

        assertEquals(1, remainders.size());
        assertEquals(ImageAspect.STENCIL.getAspectMask(), remainders.get(0).getAspectMask());
    }

    @Test
    void containedRangeIsReportedAndOutsideRangeIsNot() {
        ResourceRange outerRange = ResourceRange.createBufferRange(4L, 8L);

        assertTrue(outerRange.contains(ResourceRange.createBufferRange(4L, 8L)));
        assertTrue(outerRange.contains(ResourceRange.createBufferRange(6L, 2L)));
        assertFalse(outerRange.contains(ResourceRange.createBufferRange(0L, 5L)));
        assertFalse(outerRange.contains(ResourceRange.createBufferRange(11L, 2L)));
    }

    @Test
    void adjacentBufferRangesDoNotOverlap() {
        ResourceRange firstRange = ResourceRange.createBufferRange(0L, 4L);
        ResourceRange secondRange = ResourceRange.createBufferRange(4L, 4L);

        assertFalse(firstRange.overlaps(secondRange));
        assertTrue(firstRange.intersection(secondRange).isEmpty());
        assertEquals(List.of(firstRange), firstRange.subtract(secondRange));
    }

    @Test
    void wrongKindAccessorsAreRejected() {
        ResourceRange bufferRange = ResourceRange.createBufferRange(0L, 8L);
        ResourceRange imageRange = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);

        assertEquals(ResourceRangeKind.BUFFER_BYTE, bufferRange.getRangeKind());
        assertEquals(ResourceRangeKind.IMAGE_SUBRESOURCE, imageRange.getRangeKind());
        assertThrows(IllegalStateException.class, bufferRange::getAspectMask);
        assertThrows(IllegalStateException.class, imageRange::getByteOffset);
        assertThrows(IllegalArgumentException.class, () -> bufferRange.overlaps(imageRange));
    }

    @Test
    void invalidRangesAreRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createBufferRange(-1L, 4L));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createBufferRange(0L, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createBufferRange(Long.MAX_VALUE, 2L));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createImageRange(0, 0, 1,
                0, 1));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createImageRange(0b1000, 0,
                1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createImageRange(1, -1, 1,
                0, 1));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createImageRange(1, 0, 0,
                0, 1));
    }

    @Test
    void equalityCoversEveryCoordinate() {
        ResourceRange firstRange = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 2, 0, 2);
        ResourceRange secondRange = ResourceRange.createImageRange(
                ImageAspect.COLOR.getAspectMask(), 0, 2, 0, 2);
        ResourceRange thirdRange = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 2, 0, 3);

        assertEquals(firstRange, secondRange);
        assertEquals(firstRange.hashCode(), secondRange.hashCode());
        assertFalse(firstRange.equals(thirdRange));
        assertFalse(firstRange.equals(null));
        assertTrue(firstRange.toString().contains("mip=0+2"));
        assertTrue(ResourceRange.createBufferRange(4L, 2L).toString().contains("offset=4"));
    }
}
