package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Verifies the composite frame compiles into one COPY task carrying one CopyImage command.
 */
class HostCompositeFrameTests {
    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(7501L, 1L, 1L, 0L);
    private static final int m_width = 64;
    private static final int m_height = 32;

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(7L, 0, 0b111L, 16384, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(2,
                        new FormatCapabilities(2, 0b11L, 0b10, true, false)));
    }

    private static HostCompositeFrame prepareFrame(long parameterToken) throws Exception {
        return HostCompositeFrame.prepare(7501L, 1L, m_execution_identity,
                CommandStreamImageFormat.B8G8R8A8_UNORM, m_width, m_height, "swapchain.color",
                9001L, 9002L, parameterToken, createCapabilities(),
                RenderingLimits.createDevelopmentDefaults(), 1L);
    }

    private static HostCompositeFrame prepareFrame() throws Exception {
        return HostCompositeFrame.prepare(7501L, 1L, m_execution_identity,
                CommandStreamImageFormat.B8G8R8A8_UNORM, m_width, m_height, "swapchain.color",
                9001L, 9002L, createCapabilities(), RenderingLimits.createDevelopmentDefaults(),
                1L);
    }

    @Test
    void aParameterTokenAddsTheMaterialBufferAsAThirdRequest() throws Exception {
        HostCompositeFrame frame = prepareFrame(9301L);

        assertEquals(3, frame.getRequestBatch().getEntries().size());
        assertEquals(BarriEww.Core.Rendering.Foundation.ResourceKind.BUFFER,
                frame.getRequestBatch().getEntries().get(2).getDescription().getResourceKind());
        /* A persistent buffer carries no host registration token: the engine owns it. */
        assertEquals(0L, frame.getRequestBatch().getEntries().get(2)
                .getExternalRegistrationIdentifier());
        assertEquals(BarriEww.Core.Rendering.Resources.ResourceOwnership.PERSISTENT,
                frame.getRequestBatch().getEntries().get(2).getDescription().getOwnership());
        /* Images keep their own identity; the material buffer is not one of them. */
        assertEquals(9001L, frame.getRequestBatch().getEntries().get(0)
                .getExternalRegistrationIdentifier());
        assertEquals(9002L, frame.getRequestBatch().getEntries().get(1)
                .getExternalRegistrationIdentifier());
        assertNotEquals(frame.getRequestBatch().getEntries().get(0)
                .getExternalRegistrationIdentifier(), 9301L);
    }

    @Test
    void preparedFrameCarriesOneCopyTaskOverBothHostImages() throws Exception {
        HostCompositeFrame frame = prepareFrame();

        assertEquals(1, frame.getFramePlan().getPasses().size());
        assertEquals(PassExecutionDomain.COMPUTE,
                frame.getFramePlan().getPasses().get(0).getExecutionDomain());
        assertEquals(1, frame.getTaskBatch().getTasks().size());
        assertEquals(RenderTaskKind.COPY, frame.getTaskBatch().getTasks().get(0).getTaskKind());
        assertEquals(1, frame.getTaskBatch().getCommandStreams().size());
        /* The bare CopyImage command: the runtime parses commands, not the writer's lane header. */
        assertEquals(64L, frame.getTaskBatch().getCommandStreams().get(0).byteSize());
        assertEquals(9001L, frame.getSourceRegistrationToken());
        assertEquals(9002L, frame.getDestinationRegistrationToken());
        assertEquals(1, frame.getFramePlan().getOutputDeclarations().size());
        assertEquals(BarriEww.Core.Rendering.Graph.GraphOutputKind.PRESENTATION,
                frame.getFramePlan().getOutputDeclarations().get(0).getOutputKind());
    }

    @Test
    void prepareRejectsSharedOrMissingRegistrationTokens() {
        RenderingOperationException sharedTokenFailure = assertThrows(
                RenderingOperationException.class,
                () -> HostCompositeFrame.prepare(7501L, 1L, m_execution_identity,
                        CommandStreamImageFormat.B8G8R8A8_UNORM, m_width, m_height,
                        "swapchain.color", 9001L, 9001L, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults(), 1L));
        assertEquals(true, sharedTokenFailure.getMessage().contains("distinct"));

        RenderingOperationException missingTokenFailure = assertThrows(
                RenderingOperationException.class,
                () -> HostCompositeFrame.prepare(7501L, 1L, m_execution_identity,
                        CommandStreamImageFormat.B8G8R8A8_UNORM, m_width, m_height,
                        "swapchain.color", 0L, 9002L, createCapabilities(),
                        RenderingLimits.createDevelopmentDefaults(), 1L));
        assertEquals(true, missingTokenFailure.getMessage().contains("positive"));
    }

    @Test
    void copyCommandStreamStartsWithTheCommandHeader() throws Exception {
        HostCompositeFrame frame = prepareFrame();
        byte[] streamBytes = new byte[8];
        for (int byteIndex = 0; byteIndex < 8; byteIndex++) {
            streamBytes[byteIndex] = frame.getTaskBatch().getCommandStreams().get(0)
                    .get(java.lang.foreign.ValueLayout.JAVA_BYTE, byteIndex);
        }
        /* Opcode 0x0041 (CopyImage), a zero reserved word and the 64-byte command size. */
        assertArrayEquals(new byte[] {0x41, 0x00, 0x00, 0x00, 0x40, 0x00, 0x00, 0x00},
                streamBytes);
    }
}
