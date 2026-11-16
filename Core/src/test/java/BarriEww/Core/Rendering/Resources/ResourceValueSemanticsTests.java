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
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for resource value equality, protocol codes and descriptor diagnostics. */
class ResourceValueSemanticsTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(2L, 2L, 2L, 0L);

    @Test
    void ownershipProtocolCodesAreExplicit() {
        assertEquals(1, ResourceOwnership.TRANSIENT.getProtocolCode());
        assertEquals(2, ResourceOwnership.ASSET.getProtocolCode());
        assertEquals(3, ResourceOwnership.PERSISTENT.getProtocolCode());
        assertEquals(4, ResourceOwnership.BORROWED.getProtocolCode());
        assertEquals(3, ImageDimension.values().length);
        assertEquals(14, ResourceUsage.values().length);
    }

    @Test
    void versionReferenceExposesGettersAndValueEquality() {
        ResourceHandle resourceHandle = new ResourceHandle(1L, 2, 3L, ResourceKind.IMAGE);
        ResourceVersionReference firstReference =
                new ResourceVersionReference(resourceHandle, 4L, 5L);
        ResourceVersionReference secondReference =
                new ResourceVersionReference(resourceHandle, 4L, 5L);

        assertEquals(resourceHandle, firstReference.getResourceHandle());
        assertEquals(4L, firstReference.getDescriptionRevision());
        assertEquals(5L, firstReference.getContentVersion());
        assertEquals(firstReference, secondReference);
        assertEquals(firstReference.hashCode(), secondReference.hashCode());
        assertNotEquals(firstReference, new ResourceVersionReference(resourceHandle, 4L, 6L));
        assertFalse(firstReference.equals(null));
        assertTrue(firstReference.toString().contains("content=5"));
    }

    @Test
    void compositeDescriptionExposesOwnershipAndRejectsAccess() {
        CompositeResourceDescription meshDescription = new CompositeResourceDescription(
                ResourceKind.MESH, ResourceOwnership.ASSET);

        assertEquals(ResourceKind.MESH, meshDescription.getResourceKind());
        assertEquals(ResourceOwnership.ASSET, meshDescription.getOwnership());
        assertTrue(meshDescription.getUsage().isEmpty());
        assertEquals(meshDescription, new CompositeResourceDescription(ResourceKind.MESH,
                ResourceOwnership.ASSET));
        assertEquals(meshDescription.hashCode(), new CompositeResourceDescription(ResourceKind.MESH,
                ResourceOwnership.ASSET).hashCode());
        assertNotEquals(meshDescription, new CompositeResourceDescription(ResourceKind.MATERIAL,
                ResourceOwnership.ASSET));
        assertTrue(meshDescription.toString().contains("MESH"));
    }

    @Test
    void canonicalReferenceComparesHandleAndRange() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(11L, 2);
        ResourceHandle imageHandle;
        ResourceHandle otherImageHandle;
        ResourceRange imageRange = ResourceRange.createImageRange(
                ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            otherImageHandle = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 8, 8, 1, 1, 1, 1,
                    Set.of(ResourceUsage.SAMPLED)), List.of(), List.of());
            imageHandle = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 8, 8, 1, 1, 1, 1,
                    Set.of(ResourceUsage.SAMPLED)), List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);

        CanonicalResourceReference firstReference = snapshot.canonicalize(imageHandle, imageRange);
        CanonicalResourceReference secondReference = snapshot.canonicalize(imageHandle, imageRange);
        assertEquals(imageHandle, firstReference.getResourceHandle());
        assertEquals(imageRange, firstReference.getRange());
        assertEquals(firstReference, secondReference);
        assertEquals(firstReference.hashCode(), secondReference.hashCode());
        assertNotEquals(firstReference, snapshot.canonicalize(otherImageHandle, imageRange));
        assertFalse(firstReference.equals(null));
        assertTrue(firstReference.toString().contains("image aspects=1"));
    }

    @Test
    void registryLookupsShareSnapshotSemantics() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(12L, 2);
        ResourceHandle bufferHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(3L)) {
            bufferHandle = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.PERSISTENT, 128L, 32L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL,
                    Set.of(ResourceUsage.STORAGE)), List.of(),
                    List.of(ResourceRange.createBufferRange(0L, 128L)));
            transaction.commit();
        }

        assertEquals(ResourceKind.BUFFER, registry.getDescription(bufferHandle).getResourceKind());
        assertEquals(bufferHandle, registry.canonicalize(bufferHandle,
                ResourceRange.createBufferRange(0L, 64L)).getResourceHandle());
        assertThrows(BarriEww.Core.Rendering.Foundation.RenderingOperationException.class,
                () -> registry.getDescription(new ResourceHandle(12L, 0, 9L, ResourceKind.BUFFER)));
    }

    @Test
    void leafEnumerationSortsTwoLeavesDeterministically() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(13L, 3);
        ResourceHandle firstLeaf;
        ResourceHandle secondLeaf;
        ResourceHandle materialHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            firstLeaf = transaction.create(new ImageResourceDescription(
                    ResourceOwnership.TRANSIENT, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 4, 4, 1, 1, 1, 1,
                    Set.of(ResourceUsage.SAMPLED)), List.of(), List.of());
            secondLeaf = transaction.create(new BufferResourceDescription(
                    ResourceOwnership.TRANSIENT, 64L, 16L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL, Set.of(ResourceUsage.STORAGE)),
                    List.of(), List.of());
            materialHandle = transaction.create(new CompositeResourceDescription(
                    ResourceKind.MATERIAL, ResourceOwnership.ASSET),
                    List.of(secondLeaf, firstLeaf), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);

        assertEquals(List.of(firstLeaf, secondLeaf), snapshot.enumerateLeaves(materialHandle));
    }
}
