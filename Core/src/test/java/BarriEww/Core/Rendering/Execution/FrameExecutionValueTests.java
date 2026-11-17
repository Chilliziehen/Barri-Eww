package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceNode;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for frame stage values, preparation baselines and reservations. */
class FrameExecutionValueTests {

    private static GraphDefinition createDefinition(long graphIdentifier, long revision) {
        return new GraphDefinition(graphIdentifier, revision,
                List.of(new RenderPassNode(1L, "pass", new RenderingDescription(List.of(),
                        List.of(), null, null), PassExecutionDomain.GRAPHICS,
                        PassSideEffect.NONE)),
                List.of(), List.of(), List.of(), List.of(), 0L);
    }

    @Test
    void stageVocabularyCoversTheDocumentedLifecycle() {
        assertEquals(16, FrameStage.values().length);
        assertEquals(FrameStage.CREATED, FrameStage.valueOf("CREATED"));
        assertEquals(FrameStage.DEVICE_ISOLATED, FrameStage.valueOf("DEVICE_ISOLATED"));
        assertEquals(6, FrameAdvanceStatus.values().length);
        assertEquals(FrameAdvanceStatus.WAITING, FrameAdvanceStatus.valueOf("WAITING"));
    }

    @Test
    void preparationBaselineKeepsConfirmedCollections() {
        ResourceNode resourceNode = new ResourceNode(70L, 1L, 1L, List.of());
        GraphPreparationBaseline baseline = new GraphPreparationBaseline(5L, 2L,
                List.of(resourceNode));

        assertEquals(5L, baseline.getGraphIdentifier());
        assertEquals(2L, baseline.getDefinitionRevision());
        assertEquals(List.of(resourceNode), baseline.getResourceNodes());
        assertThrows(IllegalArgumentException.class,
                () -> new GraphPreparationBaseline(0L, 1L, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new GraphPreparationBaseline(1L, 0L, List.of()));
    }

    @Test
    void reservationRequiresMatchingIdentityAndNonNegativeAttempts() {
        GraphDefinition definition = createDefinition(5L, 2L);
        FrameReservation reservation = new FrameReservation(new ExecutionIdentity(5L, 2L, 1L, 0L),
                definition, 1);
        assertEquals(5L, reservation.getExecutionIdentity().getGraphIdentifier());
        assertEquals(2L, reservation.getExecutionIdentity().getDefinitionRevision());
        assertEquals(definition, reservation.getGraphDefinition());
        assertEquals(1, reservation.getReplanAttemptCount());

        assertThrows(IllegalArgumentException.class, () -> new FrameReservation(
                new ExecutionIdentity(6L, 2L, 1L, 0L), definition, 0));
        assertThrows(IllegalArgumentException.class, () -> new FrameReservation(
                new ExecutionIdentity(5L, 3L, 1L, 0L), definition, 0));
        assertThrows(IllegalArgumentException.class, () -> new FrameReservation(
                new ExecutionIdentity(5L, 2L, 1L, 0L), definition, -1));
        assertTrue(reservation.getGraphDefinition().getPassNodes().size() == 1);
    }
}
