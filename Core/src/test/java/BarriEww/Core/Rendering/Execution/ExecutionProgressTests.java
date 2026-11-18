package BarriEww.Core.Rendering.Execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for presentation configuration and execution progress values. */
class ExecutionProgressTests {

    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(171L, 1L, 1L, 0L);

    private static PresentationConfiguration createClearConfiguration() {
        return new PresentationConfiguration(0x1000L, 0L, 1L, 1920, 1080, 1, 2, 3,
                PresentationMode.CLEAR, PresentationMode.CLEAR, "", 0.0f, 0.0f, 0.0f, 1.0f,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.UNKNOWN,
                PresentationCompositionPolicy.EXACT_COPY, PresentationHostContentKind.FULL_FRAME);
    }

    @Test
    void clearConfigurationNeedsNoHostRegistration() {
        PresentationConfiguration configuration = createClearConfiguration();
        assertEquals(0x1000L, configuration.getSurfaceHandle());
        assertEquals(0L, configuration.getHostImageRegistrationIdentifier());
        assertEquals(PresentationMode.CLEAR, configuration.getMode());
        assertEquals(PresentationMode.CLEAR, configuration.getFallbackMode());
        assertEquals(1920, configuration.getFramebufferWidth());
        assertEquals(3, configuration.getFramesInFlight());
        assertEquals("", configuration.getGraphOutputName());

        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(0L, 0L,
                1L, 1920, 1080, 1, 2, 3, PresentationMode.CLEAR, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.SRGB_ENCODED,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                1L, 0, 1080, 1, 2, 3, PresentationMode.CLEAR, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.SRGB_ENCODED,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                1L, 1920, 1080, 1, 2, 3, PresentationMode.CLEAR, PresentationMode.CLEAR, "",
                Float.NaN, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.SRGB_ENCODED,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                1L, 1920, 1080, 1, 2, 3, PresentationMode.CLEAR,
                PresentationMode.WORLD_WITH_HOST_OVERLAY, "", 0.0f, 0.0f, 0.0f, 1.0f,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.UNKNOWN,
                PresentationCompositionPolicy.EXACT_COPY, PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                1L, 1920, 1080, 1, 2, 3, PresentationMode.HOST_COPY, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.SRGB_ENCODED,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
    }

    @Test
    void overlayConfigurationRequiresKnownEncodingsAndExactOutputName() {
        PresentationConfiguration overlayConfiguration = new PresentationConfiguration(0x1000L,
                9L, 2L, 1280, 720, 1, 2, 2, PresentationMode.WORLD_WITH_HOST_OVERLAY,
                PresentationMode.HOST_COPY, "worldColor", 0.1f, 0.2f, 0.3f, 1.0f,
                PresentationColorEncoding.SRGB_ENCODED, PresentationColorEncoding.SRGB_ENCODED,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.PREMULTIPLIED,
                PresentationCompositionPolicy.SAME_ENCODING_BLEND,
                PresentationHostContentKind.GUI_ONLY);
        assertEquals("worldColor", overlayConfiguration.getGraphOutputName());
        assertEquals(PresentationHostContentKind.GUI_ONLY,
                overlayConfiguration.getHostContentKind());

        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(0x1000L,
                9L, 2L, 1280, 720, 1, 2, 2, PresentationMode.WORLD_WITH_HOST_OVERLAY,
                PresentationMode.CLEAR, "worldColor", 0.1f, 0.2f, 0.3f, 1.0f,
                PresentationColorEncoding.SRGB_ENCODED, PresentationColorEncoding.SRGB_ENCODED,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.PREMULTIPLIED,
                PresentationCompositionPolicy.SAME_ENCODING_BLEND,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(0x1000L,
                9L, 2L, 1280, 720, 1, 2, 2, PresentationMode.WORLD_WITH_HOST_OVERLAY,
                PresentationMode.CLEAR, " ", 0.1f, 0.2f, 0.3f, 1.0f,
                PresentationColorEncoding.SRGB_ENCODED, PresentationColorEncoding.SRGB_ENCODED,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.PREMULTIPLIED,
                PresentationCompositionPolicy.SAME_ENCODING_BLEND,
                PresentationHostContentKind.GUI_ONLY));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(0x1000L,
                9L, 2L, 1280, 720, 1, 2, 2, PresentationMode.WORLD_WITH_HOST_OVERLAY,
                PresentationMode.CLEAR, "worldColor", 0.1f, 0.2f, 0.3f, 1.0f,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.SRGB_ENCODED,
                PresentationColorEncoding.SRGB_ENCODED, PresentationAlphaMode.PREMULTIPLIED,
                PresentationCompositionPolicy.SAME_ENCODING_BLEND,
                PresentationHostContentKind.GUI_ONLY));
    }

    @Test
    void progressDistinguishesTerminalRecordingFromDeviceCompletion() {
        ExecutionProgress completedProgress = new ExecutionProgress(m_execution_identity,
                ExecutionState.COMPLETED, 4, 4, 4, List.of(), 0L, null, false, false, null);
        assertTrue(completedProgress.isRecordingTerminal());
        assertTrue(completedProgress.isDeviceComplete());
        assertEquals(4, completedProgress.getRecordedTaskCount());
        assertNull(completedProgress.getFailure());
        assertNull(completedProgress.getPresentationOutcome());

        ExecutionProgress cancelledProgress = new ExecutionProgress(m_execution_identity,
                ExecutionState.CANCELLED_BEFORE_SUBMIT, 2, 2, 4, List.of(), 0L, null, true, false,
                null);
        assertFalse(cancelledProgress.isDeviceComplete());
        ExecutionProgress lostProgress = new ExecutionProgress(m_execution_identity,
                ExecutionState.DEVICE_LOST, 4, 4, 4, List.of(), 0L, null, false, false, null);
        assertFalse(lostProgress.isDeviceComplete());
        ExecutionProgress waitingProgress = new ExecutionProgress(m_execution_identity,
                ExecutionState.RECORDED, 4, 2, 4, List.of(), 0L, null, true, false,
                new PresentationOutcome(PresentationOutcomeState.ACQUIRED, false,
                        PresentationOutcome.getNotCalledResult(),
                        PresentationOutcome.getNotCalledResult(), 1L, 1L));
        assertFalse(waitingProgress.isRecordingTerminal());
        assertTrue(waitingProgress.hasUnsubmittedWork());
        assertEquals(PresentationOutcomeState.ACQUIRED,
                waitingProgress.getPresentationOutcome().getState());

        assertThrows(IllegalArgumentException.class, () -> new ExecutionProgress(
                m_execution_identity, ExecutionState.RECORDING, -1, 0, 0, List.of(), 0L, null,
                false, false, null));
    }

    @Test
    void configurationAccessorsExposeEveryFieldAndRejectRemainingInvalidInputs() {
        PresentationConfiguration configuration = new PresentationConfiguration(0x2000L, 7L,
                4L, 800, 600, 3, 5, 2, PresentationMode.HOST_COPY, PresentationMode.CLEAR,
                "worldColor", 0.25f, 0.5f, 0.75f, 1.0f, PresentationColorEncoding.LINEAR,
                PresentationColorEncoding.SRGB_ENCODED, PresentationColorEncoding.LINEAR,
                PresentationAlphaMode.STRAIGHT, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME);

        assertEquals(0x2000L, configuration.getSurfaceHandle());
        assertEquals(7L, configuration.getHostImageRegistrationIdentifier());
        assertEquals(4L, configuration.getHostGeneration());
        assertEquals(800, configuration.getFramebufferWidth());
        assertEquals(600, configuration.getFramebufferHeight());
        assertEquals(3, configuration.getHostFormat());
        assertEquals(5, configuration.getRequestedSurfaceFormat());
        assertEquals(2, configuration.getFramesInFlight());
        assertEquals(PresentationMode.HOST_COPY, configuration.getMode());
        assertEquals(PresentationMode.CLEAR, configuration.getFallbackMode());
        assertEquals("worldColor", configuration.getGraphOutputName());
        assertEquals(0.25f, configuration.getClearRed(), 0.0f);
        assertEquals(0.5f, configuration.getClearGreen(), 0.0f);
        assertEquals(0.75f, configuration.getClearBlue(), 0.0f);
        assertEquals(1.0f, configuration.getClearAlpha(), 0.0f);
        assertEquals(PresentationColorEncoding.LINEAR, configuration.getWorldColorEncoding());
        assertEquals(PresentationColorEncoding.SRGB_ENCODED, configuration.getHostColorEncoding());
        assertEquals(PresentationColorEncoding.LINEAR, configuration.getOutputColorEncoding());
        assertEquals(PresentationAlphaMode.STRAIGHT, configuration.getHostAlphaMode());
        assertEquals(PresentationCompositionPolicy.EXACT_COPY,
                configuration.getCompositionPolicy());
        assertEquals(PresentationHostContentKind.FULL_FRAME, configuration.getHostContentKind());

        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                0L, 800, 600, 3, 5, 2, PresentationMode.CLEAR, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.LINEAR,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 0L,
                1L, 800, 600, 3, 5, 0, PresentationMode.CLEAR, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.LINEAR,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, -1L,
                1L, 800, 600, 3, 5, 1, PresentationMode.HOST_COPY, PresentationMode.CLEAR, "",
                0.0f, 0.0f, 0.0f, 1.0f, PresentationColorEncoding.UNKNOWN,
                PresentationColorEncoding.UNKNOWN, PresentationColorEncoding.LINEAR,
                PresentationAlphaMode.UNKNOWN, PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.FULL_FRAME));
        assertThrows(IllegalArgumentException.class, () -> new PresentationConfiguration(1L, 7L,
                1L, 800, 600, 3, 5, 1, PresentationMode.WORLD_WITH_HOST_OVERLAY,
                PresentationMode.CLEAR, "worldColor", 0.0f, 0.0f, 0.0f, 1.0f,
                PresentationColorEncoding.LINEAR, PresentationColorEncoding.LINEAR,
                PresentationColorEncoding.LINEAR, PresentationAlphaMode.UNKNOWN,
                PresentationCompositionPolicy.EXACT_COPY,
                PresentationHostContentKind.GUI_ONLY));
    }
}
