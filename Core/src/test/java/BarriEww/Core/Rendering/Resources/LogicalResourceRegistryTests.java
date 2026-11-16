package BarriEww.Core.Rendering.Resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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

/** Unit tests for logical identity issuing, publication and frozen snapshots. */
class LogicalResourceRegistryTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(1L, 1L, 1L, 0L);

    private static ImageResourceDescription createImageDescription() {
        return new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                16, 16, 1, 1, 1, 1, Set.of(ResourceUsage.COLOR_ATTACHMENT));
    }

    private static BufferResourceDescription createBufferDescription() {
        return new BufferResourceDescription(ResourceOwnership.TRANSIENT, 256L, 16L,
                CommandStreamBufferMemoryKind.DEVICE_LOCAL, Set.of(ResourceUsage.STORAGE));
    }

    @Test
    void createdResourceIsVisibleToFrozenSnapshot() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 4);
        ResourceHandle imageHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }

        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        assertEquals(m_execution_identity, snapshot.getExecutionIdentity());
        assertEquals(2L, snapshot.getRegistryRevision());
        assertEquals(1L, snapshot.getDescriptionRevision(imageHandle));
        assertEquals(1L, snapshot.getContentVersion(imageHandle));
        assertTrue(snapshot.getDependencies(imageHandle).isEmpty());
        assertTrue(snapshot.getInitialContentRanges(imageHandle).isEmpty());
        assertEquals(ResourceKind.IMAGE, snapshot.getDescription(imageHandle).getResourceKind());
    }

    @Test
    void abortedTransactionReturnsSlotButNeverReissuesTheGeneration()
            throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        ResourceHandle abandonedHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            abandonedHandle = transaction.create(createImageDescription(), List.of(), List.of());
        }

        ResourceHandle recreatedHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            recreatedHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }

        assertEquals(abandonedHandle.getSlotIndex(), recreatedHandle.getSlotIndex());
        assertNotEquals(abandonedHandle.getSlotGeneration(),
                recreatedHandle.getSlotGeneration());

        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        assertThrows(RenderingOperationException.class,
                () -> snapshot.getDescription(abandonedHandle));
        assertEquals(ResourceKind.IMAGE, snapshot.getDescription(recreatedHandle).getResourceKind());
    }

    @Test
    void removingAResourceFreesItsSlotForAHigherGeneration()
            throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        ResourceHandle firstHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            firstHandle = transaction.create(createBufferDescription(), List.of(), List.of());
            transaction.commit();
        }

        LogicalResourceSnapshot firstSnapshot = registry.freeze(m_execution_identity);

        ResourceHandle secondHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            transaction.remove(firstHandle);
            transaction.commit();
        }
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            secondHandle = transaction.create(createBufferDescription(), List.of(), List.of());
            transaction.commit();
        }

        assertEquals(firstHandle.getSlotIndex(), secondHandle.getSlotIndex());
        assertTrue(secondHandle.getSlotGeneration() > firstHandle.getSlotGeneration());
        assertEquals(ResourceKind.BUFFER,
                firstSnapshot.getDescription(firstHandle).getResourceKind());
    }

    @Test
    void contentAndDescriptionVersionsAdvanceOnlyForward() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        ResourceHandle imageHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }

        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            transaction.replaceContent(imageHandle, 2L, List.of());
            assertThrows(IllegalArgumentException.class,
                    () -> transaction.replaceContent(imageHandle, 2L, List.of()));
            transaction.replaceDescription(imageHandle,
                    new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                            ImageDimension.TWO_DIMENSIONAL,
                            CommandStreamImageFormat.R8G8B8A8_UNORM, 32, 16, 1, 1, 1, 1,
                            Set.of(ResourceUsage.COLOR_ATTACHMENT)),
                    List.of(), List.of());
            transaction.commit();
        }

        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        assertEquals(2L, snapshot.getContentVersion(imageHandle));
        assertEquals(2L, snapshot.getDescriptionRevision(imageHandle));
        ImageResourceDescription description =
                (ImageResourceDescription) snapshot.getDescription(imageHandle);
        assertEquals(32, description.getWidth());
    }

    @Test
    void kindChangeAndProviderMismatchAreRejected() {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        ResourceHandle imageHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }

        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            assertThrows(IllegalArgumentException.class,
                    () -> transaction.replaceDescription(imageHandle, createBufferDescription(),
                            List.of(), List.of()));
        }
        try (ResourceEditTransaction transaction = registry.beginEdit(2L)) {
            assertThrows(IllegalArgumentException.class,
                    () -> transaction.replaceDescription(imageHandle, createImageDescription(),
                            List.of(), List.of()));
        }
    }

    @Test
    void removingAReferencedDependencyFailsAtCommit() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 2);
        ResourceHandle imageHandle;
        ResourceHandle materialHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(), List.of());
            materialHandle = transaction.create(
                    new CompositeResourceDescription(ResourceKind.MATERIAL,
                            ResourceOwnership.ASSET),
                    List.of(imageHandle), List.of());
            transaction.commit();
        }

        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            transaction.remove(imageHandle);
            assertThrows(IllegalArgumentException.class, transaction::commit);
        }
        LogicalResourceSnapshot snapshot = assertDoesNotClose(registry);
        assertEquals(List.of(imageHandle), snapshot.getDependencies(materialHandle));
    }

    private static LogicalResourceSnapshot assertDoesNotClose(LogicalResourceRegistry registry) {
        return registry.freeze(m_execution_identity);
    }

    @Test
    void compositeDependencyCycleIsRejectedAtCommit() {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 2);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            ResourceHandle imageHandle =
                    transaction.create(createImageDescription(), List.of(), List.of());
            ResourceHandle materialHandle = transaction.create(
                    new CompositeResourceDescription(ResourceKind.MATERIAL,
                            ResourceOwnership.ASSET), List.of(imageHandle), List.of());
            transaction.replaceDescription(imageHandle, createImageDescription(),
                    List.of(materialHandle), List.of());
            assertThrows(IllegalArgumentException.class, transaction::commit);
        }
    }

    @Test
    void budgetAndDoubleTransactionAndClosedStateAreRejected() {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            transaction.create(createImageDescription(), List.of(), List.of());
            assertThrows(IllegalStateException.class, () -> registry.beginEdit(1L));
            assertThrows(IllegalStateException.class,
                    () -> transaction.create(createImageDescription(), List.of(), List.of()));
        }
        registry.close();
        registry.close();
        assertTrue(registry.isClosed());
        assertThrows(IllegalStateException.class, () -> registry.beginEdit(1L));
        assertThrows(IllegalStateException.class, () -> registry.freeze(m_execution_identity));
    }

    @Test
    void snapshotRejectsCompositeAccessAndClosedReads() throws RenderingOperationException {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 2);
        ResourceHandle imageHandle;
        ResourceHandle materialHandle;
        ResourceRange imageRange = ResourceRange.createImageRange(
                ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            imageHandle = transaction.create(createImageDescription(), List.of(),
                    List.of(imageRange));
            materialHandle = transaction.create(
                    new CompositeResourceDescription(ResourceKind.MATERIAL,
                            ResourceOwnership.ASSET), List.of(imageHandle), List.of());
            transaction.commit();
        }

        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        assertEquals(List.of(imageRange), snapshot.getInitialContentRanges(imageHandle));
        assertEquals(imageHandle, snapshot.canonicalize(imageHandle, imageRange)
                .getResourceHandle());
        assertEquals(List.of(imageHandle), snapshot.enumerateLeaves(materialHandle));
        RenderingOperationException typeMismatch = assertThrows(RenderingOperationException.class,
                () -> snapshot.canonicalize(materialHandle, imageRange));
        assertEquals(RenderingErrorCode.TYPE_MISMATCH, typeMismatch.getFailure().getErrorCode());

        snapshot.close();
        assertTrue(snapshot.isClosed());
        assertThrows(RenderingOperationException.class,
                () -> snapshot.getDescription(imageHandle));
    }

    @Test
    void descriptionsRejectInvalidSpecificationsAndRanges() {
        assertThrows(IllegalArgumentException.class, () -> new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, 0, 16, 1, 1, 1, 1,
                Set.of(ResourceUsage.SAMPLED)));
        assertThrows(IllegalArgumentException.class, () -> new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 1, 1, 1, 3,
                Set.of(ResourceUsage.SAMPLED)));
        assertThrows(IllegalArgumentException.class, () -> new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 1, 1, 1, 1,
                Set.of(ResourceUsage.VERTEX)));
        assertThrows(IllegalArgumentException.class, () -> new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.R8G8B8A8_UNORM, 16, 16, 2, 1, 1, 1,
                Set.of(ResourceUsage.SAMPLED)));
        assertThrows(IllegalArgumentException.class, () -> new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, 0L, 16L, CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                Set.of(ResourceUsage.STORAGE)));
        assertThrows(IllegalArgumentException.class, () -> new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, 16L, 3L, CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                Set.of(ResourceUsage.STORAGE)));
        assertThrows(IllegalArgumentException.class, () -> new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, 16L, 16L, CommandStreamBufferMemoryKind.NONE,
                Set.of(ResourceUsage.STORAGE)));
        assertThrows(IllegalArgumentException.class, () -> new BufferResourceDescription(
                ResourceOwnership.TRANSIENT, 16L, 16L, CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                Set.of(ResourceUsage.SAMPLED)));
        assertThrows(IllegalArgumentException.class, () -> new CompositeResourceDescription(
                ResourceKind.IMAGE, ResourceOwnership.ASSET));
        assertThrows(IllegalArgumentException.class, () -> new ResourceVersionReference(
                new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE), 0L, 1L));

        ImageResourceDescription depthDescription = new ImageResourceDescription(
                ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                CommandStreamImageFormat.D32_FLOAT, 16, 16, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT));
        assertThrows(IllegalArgumentException.class, () -> depthDescription.validateRange(
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)));
        assertThrows(IllegalArgumentException.class, () -> depthDescription.validateRange(
                ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 1, 1, 0, 1)));
        assertThrows(IllegalArgumentException.class, () -> depthDescription.validateRange(
                ResourceRange.createBufferRange(0L, 4L)));
        assertThrows(IllegalArgumentException.class, () -> createBufferDescription()
                .validateRange(ResourceRange.createBufferRange(250L, 16L)));
        assertThrows(IllegalArgumentException.class, () -> createBufferDescription()
                .validateRange(ResourceRange.createImageRange(
                        ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)));
        assertThrows(IllegalArgumentException.class, () -> new CompositeResourceDescription(
                ResourceKind.MESH, ResourceOwnership.ASSET)
                .validateRange(ResourceRange.createBufferRange(0L, 4L)));
    }

    @Test
    void recordRejectsKindMismatchSelfDependencyAndInvalidInitialRange() {
        assertThrows(IllegalArgumentException.class, () -> new LogicalResourceRecord(
                new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE), createBufferDescription(),
                1L, 1L, List.of(), List.of(), 1L));
        assertThrows(IllegalArgumentException.class, () -> {
            ResourceHandle imageHandle = new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);
            new LogicalResourceRecord(imageHandle, createImageDescription(), 1L, 1L,
                    List.of(imageHandle), List.of(), 1L);
        });
        assertThrows(IllegalArgumentException.class, () -> new LogicalResourceRecord(
                new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE), createImageDescription(),
                1L, 1L, List.of(), List.of(ResourceRange.createImageRange(
                        ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1)), 1L));
        assertThrows(IllegalArgumentException.class, () -> new LogicalResourceRecord(
                new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE), createImageDescription(),
                0L, 1L, List.of(), List.of(), 1L));
        assertThrows(IllegalArgumentException.class, () -> new LogicalResourceRecord(
                new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE), createImageDescription(),
                1L, 1L, List.of(), List.of(), 0L));
    }

    @Test
    void transactionRejectsForeignHandlesAndFinishedUse() {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 2);
        ResourceHandle publishedHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            publishedHandle = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
            assertThrows(IllegalStateException.class, () -> transaction.remove(publishedHandle));
        }
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            ResourceHandle foreignHandle = new ResourceHandle(9L, 0, 1L, ResourceKind.IMAGE);
            assertThrows(IllegalStateException.class, () -> transaction.remove(foreignHandle));
            assertThrows(IllegalArgumentException.class,
                    () -> transaction.create(createImageDescription(), List.of(foreignHandle),
                            List.of()));
        }
    }

    @Test
    void registryRejectsCallsFromAnotherThread() {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(7L, 1);
        Throwable[] capturedFailure = new Throwable[1];
        Thread otherThread = new Thread(() -> {
            try {
                registry.beginEdit(1L);
            } catch (Throwable failure) {
                capturedFailure[0] = failure;
            }
        });
        otherThread.start();
        try {
            otherThread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        assertTrue(capturedFailure[0] instanceof IllegalStateException);
    }
}
