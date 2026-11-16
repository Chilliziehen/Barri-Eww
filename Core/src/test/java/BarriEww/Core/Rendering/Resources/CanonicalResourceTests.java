package BarriEww.Core.Rendering.Resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for whole ranges, derived slices, canonical idempotence and expansion budgets. */
class CanonicalResourceTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(3L, 3L, 3L, 0L);

    private static ImageResourceDescription createImageDescription() {
        return new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                16, 16, 1, 3, 2, 1, Set.of(ResourceUsage.SAMPLED));
    }

    @Test
    void wholeRangesCoverTheFullDescription() {
        ImageResourceDescription imageDescription = createImageDescription();
        ResourceRange imageWholeRange = imageDescription.getWholeRange();

        assertEquals(ImageAspect.COLOR.getAspectMask(), imageWholeRange.getAspectMask());
        assertEquals(0, imageWholeRange.getBaseMipLevel());
        assertEquals(3, imageWholeRange.getMipLevelCount());
        assertEquals(0, imageWholeRange.getBaseArrayLayer());
        assertEquals(2, imageWholeRange.getArrayLayerCount());
        imageDescription.validateRange(imageWholeRange);

        ImageResourceDescription depthDescription = new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.D24_UNORM_S8_UINT, 8, 8, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT));
        ResourceRange depthWholeRange = depthDescription.getWholeRange();
        assertEquals(ImageAspect.DEPTH.getAspectMask() | ImageAspect.STENCIL.getAspectMask(),
                depthWholeRange.getAspectMask());
        depthDescription.validateRange(depthWholeRange);

        ImageResourceDescription depthOnlyDescription = new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.D32_FLOAT, 8, 8, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT));
        assertEquals(ImageAspect.DEPTH.getAspectMask(),
                depthOnlyDescription.getWholeRange().getAspectMask());

        BufferResourceDescription bufferDescription = new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, 512L, 16L, CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                Set.of(ResourceUsage.STORAGE));
        ResourceRange bufferWholeRange = bufferDescription.getWholeRange();
        assertEquals(0L, bufferWholeRange.getByteOffset());
        assertEquals(512L, bufferWholeRange.getByteCount());
        bufferDescription.validateRange(bufferWholeRange);

        CompositeResourceDescription compositeDescription = new CompositeResourceDescription(
                ResourceKind.MATERIAL, ResourceOwnership.ASSET);
        assertThrows(IllegalArgumentException.class, compositeDescription::getWholeRange);
    }

    @Test
    void derivedBufferSlicesComposeWithCheckedOffsets() {
        ResourceRange parentRange = ResourceRange.createBufferRange(64L, 128L);

        ResourceRange slice = ResourceRange.createDerivedBufferRange(parentRange, 16L, 32L);
        assertEquals(80L, slice.getByteOffset());
        assertEquals(32L, slice.getByteCount());
        assertTrue(parentRange.contains(slice));

        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedBufferRange(parentRange, 120L, 16L));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedBufferRange(parentRange, -1L, 8L));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedBufferRange(parentRange, 0L, 0L));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createDerivedBufferRange(
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                0L, 4L));
    }

    @Test
    void derivedImageBoxesComposeWithCheckedOffsets() {
        ResourceRange parentRange = ResourceRange.createImageRange(
                ImageAspect.COLOR.getAspectMask(), 1, 2, 2, 2);

        ResourceRange box = ResourceRange.createDerivedImageRange(parentRange, 1, 1, 1, 1);
        assertEquals(2, box.getBaseMipLevel());
        assertEquals(3, box.getBaseArrayLayer());
        assertTrue(parentRange.contains(box));

        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedImageRange(parentRange, 2, 2, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedImageRange(parentRange, 0, 1, 2, 1));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceRange.createDerivedImageRange(parentRange, -1, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ResourceRange.createDerivedImageRange(
                ResourceRange.createBufferRange(0L, 8L), 0, 1, 0, 1));
    }

    @Test
    void canonicalizeIsIdempotentAndRevalidatesRanges() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(21L, 2);
        ResourceHandle imageHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 2, 0, 1);

        CanonicalResourceReference reference = snapshot.canonicalize(imageHandle, range);
        CanonicalResourceReference repeated = snapshot.canonicalize(reference);
        assertEquals(reference, repeated);
        assertThrows(IllegalArgumentException.class, () -> snapshot.canonicalize(
                new CanonicalResourceReference(imageHandle,
                        ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 4, 0,
                                1))));
    }

    @Test
    void expansionBudgetsAreEnforced() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(22L, 3);
        ResourceHandle firstLeaf;
        ResourceHandle secondLeaf;
        ResourceHandle materialHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            firstLeaf = transaction.create(createImageDescription(), List.of(), List.of());
            secondLeaf = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, 64L, 16L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL, Set.of(ResourceUsage.STORAGE)),
                    List.of(), List.of());
            materialHandle = transaction.create(new CompositeResourceDescription(
                    ResourceKind.MATERIAL, ResourceOwnership.ASSET),
                    List.of(firstLeaf, secondLeaf), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);

        assertEquals(List.of(firstLeaf, secondLeaf),
                snapshot.enumerateLeaves(materialHandle, 2, 4));
        assertThrows(IllegalArgumentException.class,
                () -> snapshot.enumerateLeaves(materialHandle, 0, 4));
        RenderingOperationException leafCountFailure = assertThrows(
                RenderingOperationException.class,
                () -> snapshot.enumerateLeaves(materialHandle, 2, 1));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                leafCountFailure.getFailure().getErrorCode());
        assertThrows(IllegalArgumentException.class, () -> snapshot.enumerateLeaves(materialHandle,
                2, 0));
    }
}
