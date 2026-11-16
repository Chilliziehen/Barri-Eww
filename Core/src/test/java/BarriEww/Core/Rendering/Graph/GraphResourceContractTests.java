package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.CanonicalResourceReference;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Resources.ResourceVersionReference;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for binding declared graph references onto one execution snapshot. */
class GraphResourceContractTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(5L, 5L, 5L, 0L);

    private static ImageResourceDescription createImageDescription() {
        return new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                16, 16, 1, 1, 1, 1, Set.of(ResourceUsage.SAMPLED));
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static LogicalResourceSnapshot createSnapshot(LogicalResourceRegistry registry,
                                                          ResourceHandle[] issuedHandles)
            throws Exception {
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(createImageDescription(), List.of(),
                    List.of(colorRange()));
            issuedHandles[1] = transaction.create(createImageDescription(), List.of(),
                    List.of(colorRange()));
            issuedHandles[2] = transaction.create(
                    new BarriEww.Core.Rendering.Resources.CompositeResourceDescription(
                            ResourceKind.MATERIAL, ResourceOwnership.ASSET),
                    List.of(issuedHandles[0], issuedHandles[1]), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    @Test
    void leafReferenceBindsThroughTheSnapshotAndBinderIsStateless() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(31L, 4);
        ResourceHandle[] issuedHandles = new ResourceHandle[3];
        LogicalResourceSnapshot snapshot = createSnapshot(registry, issuedHandles);
        GraphResourceBinder binder = new GraphResourceBinder(snapshot);

        ResourceReference leafReference = ResourceReference.forLeaf(issuedHandles[0], colorRange());
        CanonicalResourceReference canonicalReference =
                binder.bindReference(leafReference, "gbuffer");

        assertEquals(issuedHandles[0], canonicalReference.getResourceHandle());
        assertEquals(colorRange(), canonicalReference.getRange());
        assertSame(snapshot, binder.getResourceSnapshot());
        assertEquals(ResourceKind.IMAGE,
                binder.bindDescription(issuedHandles[0]).getResourceKind());
        ResourceVersionReference versionReference = binder.bindVersions(issuedHandles[0]);
        assertEquals(1L, versionReference.getDescriptionRevision());
        assertEquals(1L, versionReference.getContentVersion());
        assertEquals(List.of(issuedHandles[0], issuedHandles[1]),
                binder.bindLeaves(issuedHandles[2]));
    }

    @Test
    void collectionBindsSelectedMembersAndRejectsUnknownKeys() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(32L, 4);
        ResourceHandle firstHandle;
        ResourceHandle secondHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            firstHandle = transaction.create(createImageDescription(), List.of(),
                    List.of(colorRange()));
            secondHandle = transaction.create(createImageDescription(), List.of(),
                    List.of(colorRange()));
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        GraphResourceBinder binder = new GraphResourceBinder(snapshot);

        ResourceMember firstMember = new ResourceMember("viewA", firstHandle, colorRange(),
                new byte[0], 1);
        ResourceMember secondMember = new ResourceMember("viewB", secondHandle, colorRange(),
                new byte[0], 1);
        ResourceNode resourceNode = new ResourceNode(90L, 0L, 1L,
                List.of(secondMember, firstMember));
        GraphDefinition definition = new GraphDefinition(1L, 1L, List.of(), List.of(resourceNode),
                List.of(), List.of(), List.of(), 0L);

        List<CanonicalResourceReference> allMembers = binder.bindReferenceMembers(
                ResourceReference.forCollection(90L, List.of()), definition, "shadow views");
        assertEquals(2, allMembers.size());
        assertEquals(firstHandle, allMembers.get(0).getResourceHandle());

        List<CanonicalResourceReference> selectedMembers = binder.bindReferenceMembers(
                ResourceReference.forCollection(90L, List.of("viewB")), definition, "shadow views");
        assertEquals(1, selectedMembers.size());
        assertEquals(secondHandle, selectedMembers.get(0).getResourceHandle());

        GraphValidationException unknownKeyFailure = assertThrows(GraphValidationException.class,
                () -> binder.bindReferenceMembers(
                        ResourceReference.forCollection(90L, List.of("missing")), definition,
                        "shadow views"));
        assertEquals(RenderingErrorCode.STALE_HANDLE,
                unknownKeyFailure.getFailure().getErrorCode());
        assertThrows(GraphValidationException.class, () -> binder.bindReferenceMembers(
                ResourceReference.forCollection(91L, List.of()), definition, "shadow views"));
    }

    @Test
    void binderRejectsCollectionWhereLeafIsRequiredAndInvalidRanges() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(33L, 4);
        ResourceHandle[] issuedHandles = new ResourceHandle[3];
        LogicalResourceSnapshot snapshot = createSnapshot(registry, issuedHandles);
        GraphResourceBinder binder = new GraphResourceBinder(snapshot);

        assertThrows(GraphValidationException.class, () -> binder.bindReference(
                ResourceReference.forCollection(90L, List.of()), "attachment"));
        GraphValidationException invalidRangeFailure = assertThrows(GraphValidationException.class,
                () -> binder.bindReference(ResourceReference.forLeaf(
                        issuedHandles[0],
                        ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 4, 0,
                                1)), "attachment"));
        assertEquals(RenderingErrorCode.INVALID_RANGE,
                invalidRangeFailure.getFailure().getErrorCode());
    }

    @Test
    void validatingAccessesCoversBothLists() throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(34L, 4);
        ResourceHandle[] issuedHandles = new ResourceHandle[3];
        LogicalResourceSnapshot snapshot = createSnapshot(registry, issuedHandles);
        GraphResourceBinder binder = new GraphResourceBinder(snapshot);
        ResourceHandle imageHandle = issuedHandles[0];
        ResourceReference leafReference = ResourceReference.forLeaf(imageHandle, colorRange());

        ResourceAccess readAccess = new ResourceAccess(leafReference, AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE, WriteCoverage.NO_DEFINED_CONTENT,
                ResourceStorePolicy.STORE, "sample");
        RenderingDescription description = new RenderingDescription(List.of(readAccess),
                List.of(), null, null);
        GraphDefinition definition = new GraphDefinition(1L, 1L, List.of(), List.of(), List.of(),
                List.of(), List.of(), 0L);

        binder.validateAccesses(description, definition);
        ResourceAccess brokenAccess = new ResourceAccess(
                ResourceReference.forCollection(77L, List.of()), AccessMode.READ,
                ResourceUsage.SAMPLED, InitializationAction.NONE, WriteCoverage.NO_DEFINED_CONTENT,
                ResourceStorePolicy.STORE, "sample");
        binder.validateAccesses(new RenderingDescription(List.of(), List.of(), null, null),
                definition);
        assertThrows(GraphValidationException.class, () -> binder.validateAccesses(
                new RenderingDescription(List.of(new ResourceAccess(
                        ResourceReference.forCollection(77L, List.of()), AccessMode.READ,
                        ResourceUsage.SAMPLED, InitializationAction.NONE,
                        WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "sample")),
                        List.of(), null, null), definition));
        assertThrows(GraphValidationException.class, () -> binder.validateAccesses(
                new RenderingDescription(List.of(), List.of(new ResourceAccess(
                        ResourceReference.forCollection(77L, List.of()), AccessMode.WRITE,
                        ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                        WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "clear")), null,
                        null), definition));
        assertTrue(brokenAccess.getSourceDescription().equals("sample"));
    }
}
