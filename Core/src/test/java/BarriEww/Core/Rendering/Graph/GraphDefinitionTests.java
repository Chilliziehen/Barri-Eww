package BarriEww.Core.Rendering.Graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for helper references, pass nodes, relations and the figure definition. */
class GraphDefinitionTests {

    private static final ResourceHandle m_image_handle =
            new ResourceHandle(1L, 0, 1L, ResourceKind.IMAGE);

    private static RenderingDescription emptyDescription() {
        return new RenderingDescription(List.of(), List.of(), null, null);
    }

    private static RenderPassNode pass(long passIdentifier, PassExecutionDomain domain) {
        return new RenderPassNode(passIdentifier, "pass" + passIdentifier, emptyDescription(),
                domain, PassSideEffect.NONE);
    }

    private static ResourceAccess readAccess() {
        return new ResourceAccess(ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.READ, ResourceUsage.SAMPLED, InitializationAction.NONE,
                WriteCoverage.NO_DEFINED_CONTENT, ResourceStorePolicy.STORE, "sample");
    }

    private static ResourceAccess writeAccess() {
        return new ResourceAccess(ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                AccessMode.WRITE, ResourceUsage.COLOR_ATTACHMENT, InitializationAction.CLEAR,
                WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, "clear");
    }

    @Test
    void helperReferenceCopiesConfigurationAndValidatesFields() {
        byte[] configuration = {4, 5};
        HelperReference helperReference = new HelperReference("dev.barrieww.shadow", 2L, 3,
                configuration);
        configuration[0] = 0;
        byte[] returnedConfiguration = helperReference.getConfigurationBytes();
        returnedConfiguration[1] = 0;

        assertEquals("dev.barrieww.shadow", helperReference.getTypeIdentifier());
        assertEquals(2L, helperReference.getImplementationRevision());
        assertEquals(3, helperReference.getConfigurationSchemaVersion());
        assertEquals(4, helperReference.getConfigurationBytes()[0]);
        assertEquals(helperReference, new HelperReference("dev.barrieww.shadow", 2L, 3,
                new byte[] {4, 5}));
        assertEquals(helperReference.hashCode(), new HelperReference("dev.barrieww.shadow", 2L, 3,
                new byte[] {4, 5}).hashCode());
        assertNotEquals(helperReference, new HelperReference("dev.barrieww.shadow", 3L, 3,
                new byte[] {4, 5}));
        assertTrue(helperReference.toString().contains("revision=2"));
        assertThrows(IllegalArgumentException.class,
                () -> new HelperReference("", 1L, 1, new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> new HelperReference("x".repeat(200), 1L, 1, new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> new HelperReference("t", 0L, 1, new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> new HelperReference("t", 1L, 0, new byte[0]));
    }

    @Test
    void relationsRequireDistinctPositiveEndpoints() {
        PreparationDependency preparationDependency = new PreparationDependency(1L, 2L);
        PassOrderConstraint orderConstraint = new PassOrderConstraint(3L, 4L);

        assertEquals(1L, preparationDependency.getBeforePassIdentifier());
        assertEquals(2L, preparationDependency.getAfterPassIdentifier());
        assertEquals(3L, orderConstraint.getBeforePassIdentifier());
        assertEquals(4L, orderConstraint.getAfterPassIdentifier());
        assertThrows(IllegalArgumentException.class, () -> new PreparationDependency(0L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new PreparationDependency(1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new PassOrderConstraint(0L, 1L));
        assertThrows(IllegalArgumentException.class, () -> new PassOrderConstraint(1L, 1L));
    }

    @Test
    void renderingDescriptionChecksAccessModesAndDiagnostics() {
        RenderingDescription description = new RenderingDescription(List.of(readAccess()),
                List.of(writeAccess()), null, null);
        assertEquals(1, description.getReadResources().size());
        assertEquals(1, description.getWriteResources().size());
        assertTrue(description.getExecutionHelper() == null);
        assertTrue(description.getAttachmentConfiguration() == null);

        assertThrows(IllegalArgumentException.class,
                () -> new RenderingDescription(List.of(writeAccess()), List.of(), null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new RenderingDescription(List.of(), List.of(readAccess()), null, null));

        RenderPassNode passNode = pass(1L, PassExecutionDomain.GRAPHICS);
        assertEquals(1L, passNode.getPassIdentifier());
        assertEquals("pass1", passNode.getName());
        assertEquals(PassExecutionDomain.GRAPHICS, passNode.getExecutionDomain());
        assertEquals(PassSideEffect.NONE, passNode.getSideEffect());
        assertTrue(passNode.toString().contains("pass1"));
        assertThrows(IllegalArgumentException.class, () -> new RenderPassNode(0L, "n",
                emptyDescription(), PassExecutionDomain.GRAPHICS, PassSideEffect.NONE));
        assertThrows(IllegalArgumentException.class, () -> new RenderPassNode(1L, " ",
                emptyDescription(), PassExecutionDomain.GRAPHICS, PassSideEffect.NONE));
    }

    @Test
    void definitionValidatesUniquenessRelationsAndCycleDetection() {
        ResourceNode resourceNode = new ResourceNode(100L, 1L, 1L, List.of());
        GraphDefinition definition = new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS),
                        pass(2L, PassExecutionDomain.COMPUTE)),
                List.of(resourceNode), List.of(new PreparationDependency(1L, 2L)),
                List.of(new PassOrderConstraint(1L, 2L)), List.of(), 0L);

        assertEquals(1L, definition.getGraphIdentifier());
        assertEquals(1L, definition.getDefinitionRevision());
        assertEquals(2, definition.getPassNodes().size());
        assertEquals(1, definition.getResourceNodes().size());
        assertEquals(1, definition.getPreparationDependencies().size());
        assertEquals(1, definition.getOrderConstraints().size());
        assertTrue(definition.getOutputDeclarations().isEmpty());
        assertEquals(0L, definition.getUploadPassIdentifier());

        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS),
                        pass(1L, PassExecutionDomain.COMPUTE)),
                List.of(), List.of(), List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS)),
                List.of(new ResourceNode(101L, 7L, 1L, List.of())),
                List.of(), List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS)), List.of(),
                List.of(new PreparationDependency(1L, 9L)), List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS)), List.of(),
                List.of(new PreparationDependency(1L, 2L), new PreparationDependency(2L, 1L)),
                List.of(), List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS)), List.of(), List.of(),
                List.of(new PassOrderConstraint(1L, 2L), new PassOrderConstraint(2L, 1L)),
                List.of(), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(pass(1L, PassExecutionDomain.GRAPHICS)), List.of(), List.of(), List.of(),
                List.of(output("a"), output("a")), 0L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(1L, 1L,
                List.of(), List.of(), List.of(), List.of(), List.of(), -1L));
    }

    private static GraphOutputDeclaration output(String name) {
        return new GraphOutputDeclaration(name, ResourceReference.forLeaf(m_image_handle,
                ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1)),
                GraphOutputKind.PRESENTATION, ResourceUsage.PRESENT);
    }

    @Test
    void uploadProducerMustLeadTheDefinitionAndRunTransfers() {
        GraphDefinition definition = new GraphDefinition(2L, 1L,
                List.of(pass(5L, PassExecutionDomain.TRANSFER),
                        pass(6L, PassExecutionDomain.GRAPHICS)),
                List.of(), List.of(), List.of(), List.of(), 5L);
        assertEquals(5L, definition.getUploadPassIdentifier());

        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(2L, 1L,
                List.of(pass(6L, PassExecutionDomain.GRAPHICS),
                        pass(5L, PassExecutionDomain.TRANSFER)),
                List.of(), List.of(), List.of(), List.of(), 5L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(2L, 1L,
                List.of(pass(5L, PassExecutionDomain.GRAPHICS)),
                List.of(), List.of(), List.of(), List.of(), 5L));
        assertThrows(IllegalArgumentException.class, () -> new GraphDefinition(2L, 1L,
                List.of(), List.of(), List.of(), List.of(), List.of(), 5L));
        assertFalse(definition.getPassNodes().isEmpty());
    }
}
