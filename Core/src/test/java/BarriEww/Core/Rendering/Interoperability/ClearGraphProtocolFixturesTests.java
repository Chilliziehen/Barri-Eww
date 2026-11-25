package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Keeps the committed device fixtures byte-identical to what the encoder produces today. */
class ClearGraphProtocolFixturesTests {

    private static byte[] readFixture(String fileName) throws Exception {
        Path fixturePath = Path.of(System.getProperty("barrieww.testDataDirectory"),
                "RenderingProtocol", fileName);
        return Files.readAllBytes(fixturePath);
    }

    @Test
    void realizeFixtureMatchesTheEncoderOutput() throws Exception {
        byte[] committed = readFixture("ClearGraphRealizationRequestVersionOne.bin");
        byte[] generated = ClearGraphProtocolFixtures.buildRealizeRequest();

        assertArrayEquals(committed, generated,
                "regenerate TestData/RenderingProtocol/ClearGraphRealizationRequestVersionOne.bin");
        assertTrue(generated.length > 96);
    }

    @Test
    void enqueueFixtureMatchesTheEncoderOutput() throws Exception {
        byte[] committed = readFixture("ClearGraphEnqueueRequestVersionOne.bin");
        byte[] generated = ClearGraphProtocolFixtures.buildEnqueueRequest();

        assertArrayEquals(committed, generated,
                "regenerate TestData/RenderingProtocol/ClearGraphEnqueueRequestVersionOne.bin");
        assertTrue(generated.length > 96);
    }

    @Test
    void fixturePlanHasClearThenLoadPassAndOneReadbackOutput() throws Exception {
        var framePlan = ClearGraphProtocolFixtures.buildPlan();

        /* Clear first, then a pass that loads what the first stored. */
        assertEquals(2, framePlan.getPasses().size());
        assertEquals(1, framePlan.getPasses().get(0).getPreparedPass()
                .getRenderingScopes().size());
        assertTrue(framePlan.getCulledPassIdentifiers().isEmpty());
        assertEquals(1, framePlan.getOutputDeclarations().size());
        assertEquals(BarriEww.Core.Rendering.Graph.GraphOutputKind.READBACK,
                framePlan.getOutputDeclarations().get(0).getOutputKind());
        assertEquals("color.readback", framePlan.getOutputDeclarations().get(0).getOutputName());
        assertEquals(1, framePlan.getPasses().get(1).getPreparedPass()
                .getRenderingScopes().size());
        assertEquals(BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy.LOAD,
                framePlan.getPasses().get(1).getPreparedPass().getRenderingScopes().get(0)
                        .getAttachmentConfiguration().getColorAttachments().get(0)
                        .getLoadPolicy());
    }

    @Test
    void loadOnlyFixtureCompilesAsBorrowedAndAsksForOneScope() throws Exception {
        var framePlan = ClearGraphProtocolFixtures.buildLoadOnlyPlan();

        /* The frame never writes: the compiler accepts it only because BORROWED resources count as
           initialized at entry. */
        assertEquals(1, framePlan.getPasses().size());
        assertEquals(1, framePlan.getPasses().get(0).getPreparedPass()
                .getRenderingScopes().size());
        assertEquals(BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy.LOAD,
                framePlan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                        .getAttachmentConfiguration().getColorAttachments().get(0)
                        .getLoadPolicy());
        assertEquals(1, framePlan.getOutputDeclarations().size());

        byte[] realize = ClearGraphProtocolFixtures.buildLoadOnlyRealizeRequest();
        byte[] enqueue = ClearGraphProtocolFixtures.buildLoadOnlyEnqueueRequest();
        assertTrue(realize.length > 96);
        assertTrue(enqueue.length > 96);
    }
}
