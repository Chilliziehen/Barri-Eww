package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Unit tests for graph references, members, nodes and declared accesses. */
class GraphValueTests {

    private static final ResourceHandle m_image_handle =
            new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);

    private static ResourceMember createMember(String memberKey) {
        return new ResourceMember(memberKey, m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                new byte[] {1, 2, 3}, 1);
    }

    @Test
    void leafReferenceExposesHandleAndRange() {
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);
        ResourceReference reference = ResourceReference.forLeaf(m_image_handle, range);

        assertEquals(ResourceReferenceKind.LEAF, reference.getReferenceKind());
        assertEquals(m_image_handle, reference.getResourceHandle());
        assertEquals(range, reference.getRange());
        assertTrue(reference.getMemberKeys().isEmpty());
        assertThrows(IllegalStateException.class, reference::getResourceNodeIdentifier);
        assertTrue(reference.toString().contains("leaf"));
    }

    @Test
    void collectionReferenceRejectsDuplicateAndBlankKeys() {
        ResourceReference reference = ResourceReference.forCollection(7L, List.of("viewA", "viewB"));

        assertEquals(ResourceReferenceKind.RESOURCE_COLLECTION, reference.getReferenceKind());
        assertEquals(7L, reference.getResourceNodeIdentifier());
        assertEquals(List.of("viewA", "viewB"), reference.getMemberKeys());
        assertThrows(IllegalStateException.class, reference::getResourceHandle);
        assertThrows(IllegalStateException.class, reference::getRange);
        assertThrows(IllegalArgumentException.class,
                () -> ResourceReference.forCollection(0L, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceReference.forCollection(1L, List.of("a", "a")));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceReference.forCollection(1L, List.of(" ")));
        assertThrows(IllegalArgumentException.class,
                () -> ResourceReference.forCollection(1L, List.of("x".repeat(200))));
        assertTrue(reference.toString().contains("collection 7"));
    }

    @Test
    void referencesCompareEveryField() {
        ResourceRange range = ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(),
                0, 1, 0, 1);
        ResourceReference firstLeaf = ResourceReference.forLeaf(m_image_handle, range);
        ResourceReference secondLeaf = ResourceReference.forLeaf(m_image_handle, range);

        assertEquals(firstLeaf, secondLeaf);
        assertEquals(firstLeaf.hashCode(), secondLeaf.hashCode());
        assertNotEquals(firstLeaf, ResourceReference.forCollection(7L, List.of()));
        assertFalse(firstLeaf.equals(null));
        assertEquals(ResourceReference.forCollection(3L, List.of("k")),
                ResourceReference.forCollection(3L, List.of("k")));
    }

    @Test
    void memberMetadataIsDefensivelyCopied() {
        byte[] metadata = {9, 8};
        ResourceMember member = new ResourceMember("view", m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                metadata, 2);
        metadata[0] = 0;
        byte[] returnedMetadata = member.getMetadataBytes();
        returnedMetadata[1] = 0;

        assertEquals("view", member.getMemberKey());
        assertEquals(m_image_handle, member.getResourceHandle());
        assertEquals(2, member.getMetadataSchemaVersion());
        assertEquals(9, member.getMetadataBytes()[0]);
        assertEquals(8, member.getMetadataBytes()[1]);
        assertEquals(member, new ResourceMember("view", m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                new byte[] {9, 8}, 2));
        assertEquals(member.hashCode(), new ResourceMember("view", m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1),
                new byte[] {9, 8}, 2).hashCode());
        assertTrue(member.toString().contains("schema=2"));
        assertThrows(IllegalArgumentException.class, () -> new ResourceMember("", m_image_handle,
                ResourceRange.createBufferRange(0L, 4L), new byte[0], 1));
        assertThrows(IllegalArgumentException.class, () -> new ResourceMember("k", m_image_handle,
                ResourceRange.createBufferRange(0L, 4L), new byte[0], 0));
    }

    @Test
    void nodeFindsMembersAndRejectsDuplicateKeys() {
        ResourceNode node = new ResourceNode(1L, 2L, 1L,
                List.of(createMember("a"), createMember("b")));

        assertEquals(Optional.of(createMember("a")), node.findMember("a"));
        assertTrue(node.findMember("missing").isEmpty());
        assertEquals(2, node.getMembers().size());
        assertEquals(1L, node.getResourceNodeIdentifier());
        assertEquals(2L, node.getProviderPassIdentifier());
        assertEquals(1L, node.getDefinitionRevision());
        assertTrue(node.toString().contains("members=2"));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourceNode(1L, 2L, 1L, List.of(createMember("a"), createMember("a"))));
        assertThrows(IllegalArgumentException.class, () -> new ResourceNode(0L, 2L, 1L, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ResourceNode(1L, -1L, 1L, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ResourceNode(1L, 2L, 0L, List.of()));
    }

    @Test
    void nodeRevisionAdvanceIsMandatoryWhenMembersChange() throws GraphValidationException {
        ResourceNode node = new ResourceNode(1L, 2L, 4L, List.of(createMember("a")));

        assertSame(node, node.withMembers(List.of(createMember("a")), 99L));
        ResourceNode advancedNode = node.withMembers(List.of(createMember("b")), 5L);
        assertEquals(5L, advancedNode.getDefinitionRevision());
        assertEquals(1, advancedNode.getMembers().size());
        GraphValidationException revisionFailure = assertThrows(GraphValidationException.class,
                () -> node.withMembers(List.of(createMember("b")), 4L));
        assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                revisionFailure.getFailure().getErrorCode());
    }

    @Test
    void accessValidationRejectsContradictoryCombinations() {
        ResourceReference reference = ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1));

        ResourceAccess readAccess = new ResourceAccess(reference, AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE, WriteCoverage.NO_DEFINED_CONTENT,
                ResourceStorePolicy.STORE, "material selection");
        assertEquals(AccessMode.READ, readAccess.getAccessMode());
        assertEquals(reference, readAccess.getResourceReference());
        assertEquals(ResourceUsage.SAMPLED, readAccess.getUsage());
        assertEquals(InitializationAction.NONE, readAccess.getInitializationAction());
        assertEquals(WriteCoverage.NO_DEFINED_CONTENT, readAccess.getWriteCoverage());
        assertEquals(ResourceStorePolicy.STORE, readAccess.getStorePolicy());
        assertEquals("material selection", readAccess.getSourceDescription());
        assertTrue(readAccess.toString().contains("material selection"));

        assertThrows(IllegalArgumentException.class, () -> new ResourceAccess(reference,
                AccessMode.READ, ResourceUsage.SAMPLED, InitializationAction.CLEAR,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "read"));
        assertThrows(IllegalArgumentException.class, () -> new ResourceAccess(reference,
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "write"));
        assertThrows(IllegalArgumentException.class, () -> new ResourceAccess(reference,
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.NONE,
                WriteCoverage.PRESERVE_UNWRITTEN, ResourceStorePolicy.DISCARD, "write"));
        assertThrows(IllegalArgumentException.class, () -> new ResourceAccess(reference,
                AccessMode.READ_WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "read write"));
        assertThrows(IllegalArgumentException.class, () -> new ResourceAccess(reference,
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.NONE,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, " "));

        ResourceAccess writeAccess = new ResourceAccess(reference, AccessMode.WRITE,
                ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR, WriteCoverage.FULL_RANGE,
                ResourceStorePolicy.STORE, "shadow");
        assertEquals(InitializationAction.CLEAR, writeAccess.getInitializationAction());
    }
}
