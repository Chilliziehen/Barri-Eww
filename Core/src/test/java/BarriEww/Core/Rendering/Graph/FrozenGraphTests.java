package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for prepared passes, frozen graphs and scope disjointness. */
class FrozenGraphTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(41L, 1L, 1L, 0L);

    private static ImageResourceDescription createImageDescription() {
        return new ImageResourceDescription(ResourceOwnership.TRANSIENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM,
                16, 16, 1, 2, 1, 1, Set.of(ResourceUsage.COLOR_ATTACHMENT));
    }

    private static LogicalResourceSnapshot createSnapshot(ResourceHandle[] issuedHandles)
            throws Exception {
        LogicalResourceRegistry registry = new LogicalResourceRegistry(41L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            issuedHandles[0] = transaction.create(createImageDescription(), List.of(), List.of());
            transaction.commit();
        }
        return registry.freeze(m_execution_identity);
    }

    private static AttachmentConfiguration createAttachment(ResourceHandle imageHandle, int baseMip,
                                                            int mipCount) {
        return new AttachmentConfiguration(0, ResourceReference.forLeaf(imageHandle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), baseMip,
                        mipCount, 0, 1)), AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                new double[] {0.0, 0.0, 0.0, 1.0}, WriteCoverage.FULL_RANGE, false);
    }

    private static PreparedRenderingScope createScope(long scopeIdentifier,
                                                      AttachmentConfiguration attachment) {
        return new PreparedRenderingScope(scopeIdentifier, new PassAttachmentConfiguration(
                List.of(attachment), null, new RenderArea(0, 0, 16, 16)));
    }

    private static PreparedPass createPreparedPass(long passIdentifier,
                                                   List<PreparedRenderingScope> scopes) {
        return new PreparedPass(passIdentifier, 1L, true,
                new RenderingDescription(List.of(), List.of(), null, null),
                new MaterialSelectionSnapshot(m_execution_identity, Map.of()), List.of(), 0L,
                List.of(), scopes);
    }

    private static GraphDefinition createDefinition(long passIdentifier) {
        return new GraphDefinition(41L, 1L,
                List.of(new RenderPassNode(passIdentifier, "gbuffer",
                        new RenderingDescription(List.of(), List.of(), null, null),
                        PassExecutionDomain.GRAPHICS, PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
    }

    @Test
    void preparedPassExposesItsFrozenContent() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        PreparedPass preparedPass = createPreparedPass(7L,
                List.of(createScope(7L, createAttachment(issuedHandles[0], 0, 1))));

        assertEquals(7L, preparedPass.getPassIdentifier());
        assertEquals(1L, preparedPass.getTransactionIdentifier());
        assertTrue(preparedPass.isEnabled());
        assertEquals(0L, preparedPass.getEstimatedTaskCount());
        assertEquals(1, preparedPass.getRenderingScopes().size());
        assertEquals(m_execution_identity, preparedPass.getExecutionIdentity());
        assertTrue(preparedPass.getDrawerConfigurations().isEmpty());
        assertTrue(preparedPass.getOutputDeclarations().isEmpty());
    }

    @Test
    void frozenGraphRejectsMismatchedSnapshotIdentity() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ExecutionIdentity otherIdentity = new ExecutionIdentity(42L, 1L, 1L, 0L);

        assertThrows(GraphValidationException.class, () -> new FrozenGraph(otherIdentity,
                createDefinition(7L), List.of(createPreparedPass(7L, List.of())), List.of(),
                snapshot, 1L));
    }

    @Test
    void frozenGraphRejectsOverlappingScopesAndAcceptsDisjointOnes() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        PreparedRenderingScope firstScope = createScope(7L,
                createAttachment(issuedHandles[0], 0, 1));
        PreparedRenderingScope overlappingScope = createScope(8L,
                createAttachment(issuedHandles[0], 0, 2));
        PreparedRenderingScope disjointScope = createScope(9L,
                createAttachment(issuedHandles[0], 1, 1));

        GraphValidationException overlapFailure = assertThrows(GraphValidationException.class,
                () -> new FrozenGraph(m_execution_identity, createDefinition(7L),
                        List.of(createPreparedPass(7L, List.of(firstScope, overlappingScope))),
                        List.of(), snapshot, 1L));
        assertEquals(RenderingErrorCode.INVALID_RANGE,
                overlapFailure.getFailure().getErrorCode());

        FrozenGraph frozenGraph = new FrozenGraph(m_execution_identity, createDefinition(7L),
                List.of(createPreparedPass(7L, List.of(firstScope, disjointScope))), List.of(),
                snapshot, 2L);
        assertEquals(2L, frozenGraph.getFrozenRevision());
        assertEquals(m_execution_identity, frozenGraph.getExecutionIdentity());
        assertEquals(7L, frozenGraph.getGraphDefinition().getPassNodes().get(0)
                .getPassIdentifier());
        assertEquals(1, frozenGraph.getPreparedPasses().size());
        assertTrue(frozenGraph.getResourceNodes().isEmpty());
        assertEquals(snapshot, frozenGraph.getResourceSnapshot());
    }

    @Test
    void frozenGraphRejectsUnknownAttachmentHandles() throws Exception {
        ResourceHandle[] issuedHandles = new ResourceHandle[1];
        LogicalResourceSnapshot snapshot = createSnapshot(issuedHandles);
        ResourceHandle staleHandle = new ResourceHandle(41L, 0, 9L, ResourceKind.IMAGE);

        assertThrows(GraphValidationException.class, () -> new FrozenGraph(m_execution_identity,
                createDefinition(7L),
                List.of(createPreparedPass(7L, List.of(
                        createScope(7L, createAttachment(staleHandle, 0, 1)),
                        createScope(8L, createAttachment(issuedHandles[0], 1, 1))))),
                List.of(), snapshot, 1L));
    }
}
