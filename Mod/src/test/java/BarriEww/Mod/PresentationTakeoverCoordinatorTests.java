package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import BarriEww.Core.Interoperability.NativeLibraryLoadingException;
import BarriEww.Core.Interoperability.NativePresentationRuntime;
import BarriEww.Core.Interoperability.NativePresentationRuntimeException;
import BarriEww.Core.Interoperability.PresentationAcquiredImage;
import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Interoperability.PresentationFrameStatus;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.slf4j.Logger;

/**
 * @note ThreadSafety: Tests use independent thread-confined fakes and static mocking serially.
 * Verifies the host-neutral presentation generation policy and its thin Core binding adapters.
 * @warning MemoryOwnership: Fake runtimes model exclusive Native runtime ownership and record close.
 */
final class PresentationTakeoverCoordinatorTests {
    private static final PresentationBootstrapHandles m_bootstrap_handles =
        new PresentationBootstrapHandles(1L, 2L, 3L, 4L, 5L, 5L, 6, 6);

    /** Verifies every first invalid or unready input permanently commits the surface to vanilla. */
    @Test
    void invalidOrUnreadyInitialConfigurePermanentlyCommitsVanilla() {
        PresentationGenerationInputs[] unavailableInputs = {
            null,
            new PresentationGenerationInputs(null, 800, 600, true, true),
            new PresentationGenerationInputs(m_bootstrap_handles, 0, 600, true, true),
            new PresentationGenerationInputs(m_bootstrap_handles, 800, -1, true, true),
            new PresentationGenerationInputs(m_bootstrap_handles, 800, 600, false, true),
            new PresentationGenerationInputs(m_bootstrap_handles, 800, 600, true, false)
        };
        for (PresentationGenerationInputs unavailableInput : unavailableInputs) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            runtimeFactory.m_next_runtime =
                new RecordingRuntime("late", runtimeFactory.m_events);
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

            assertFalse(coordinator.configure(unavailableInput));
            assertFalse(coordinator.configure(readyInputs(800, 600)));

            assertEquals(0, runtimeFactory.m_create_count);
            assertFalse(coordinator.isTakenOver());
        }
    }

    /** Verifies configure primes one frame before committing the first ready generation. */
    @Test
    void readyInitialGenerationCreatesRuntimeOnce() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

        assertTrue(coordinator.configure(readyInputs(800, 600)));

        assertEquals(1, runtimeFactory.m_create_count);
        assertEquals(2, runtimeFactory.m_frames_in_flight_count);
        assertEquals(m_bootstrap_handles, runtimeFactory.m_bootstrap_handles);
        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first"),
            runtimeFactory.m_events);
        assertEquals(1, runtime.m_begin_count);
        assertEquals(1, runtime.m_present_count);
        assertEquals(0.08f, runtime.m_clear_red);
        assertEquals(0.72f, runtime.m_clear_green);
        assertEquals(0.93f, runtime.m_clear_blue);
        assertTrue(coordinator.isTakenOver());
        assertFalse(coordinator.requiresReconfiguration());
    }

    /** Verifies unavailable prime acquisition closes the candidate without submitting. */
    @Test
    void unavailablePrimeBeginClosesCandidateAndReturnsFalse() {
        for (PresentationFrameStatus beginStatus : List.of(
            PresentationFrameStatus.SURFACE_UNAVAILABLE,
            PresentationFrameStatus.RECREATE_REQUIRED)) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
            runtime.m_begin_status = beginStatus;
            runtimeFactory.m_next_runtime = runtime;
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

            assertFalse(coordinator.configure(readyInputs(800, 600)));

            assertEquals(List.of(
                "create:candidate", "begin:candidate:800x600", "close:candidate"),
                runtimeFactory.m_events);
            assertEquals(0, runtime.m_present_count);
            assertEquals(1, runtime.m_close_count);
            assertFalse(coordinator.isTakenOver());

            runtimeFactory.m_next_runtime =
                new RecordingRuntime("retry", runtimeFactory.m_events);
            assertFalse(coordinator.configure(readyInputs(1024, 768)));
            assertEquals(1, runtimeFactory.m_create_count);
        }
    }

    /** Verifies unavailable prime submission closes the candidate and returns false. */
    @Test
    void unavailablePrimeSubmitClosesCandidateAndReturnsFalse() {
        for (PresentationFrameStatus submitStatus : List.of(
            PresentationFrameStatus.SURFACE_UNAVAILABLE,
            PresentationFrameStatus.RECREATE_REQUIRED)) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
            runtime.m_submit_status = submitStatus;
            runtimeFactory.m_next_runtime = runtime;
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

            assertFalse(coordinator.configure(readyInputs(800, 600)));

            assertEquals(List.of("create:candidate", "begin:candidate:800x600",
                "submit:candidate", "close:candidate"), runtimeFactory.m_events);
            assertEquals(1, runtime.m_present_count);
            assertEquals(1, runtime.m_close_count);
            assertFalse(coordinator.isTakenOver());
        }
    }

    /** Verifies a checked prime begin failure closes the candidate and preserves context. */
    @Test
    void checkedPrimeBeginFailureClosesCandidateAndReturnsFalse() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
        NativePresentationRuntimeException beginFailure = runtimeFailure("primeBegin");
        runtime.m_begin_failure = beginFailure;
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);

        assertFalse(coordinator.configure(readyInputs(800, 600)));

        assertEquals(1, runtime.m_close_count);
        assertEquals(0, runtime.m_present_count);
        assertFalse(coordinator.isTakenOver());
        verify(logger).error(any(String.class), org.mockito.ArgumentMatchers.same(beginFailure));
    }

    /** Verifies a checked prime submit failure closes the candidate and preserves context. */
    @Test
    void checkedPrimeSubmitFailureClosesCandidateAndReturnsFalse() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
        NativePresentationRuntimeException submitFailure = runtimeFailure("primeSubmit");
        runtime.m_submit_failure = submitFailure;
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);

        assertFalse(coordinator.configure(readyInputs(800, 600)));

        assertEquals(1, runtime.m_close_count);
        assertEquals(1, runtime.m_present_count);
        assertFalse(coordinator.isTakenOver());
        verify(logger).error(any(String.class), org.mockito.ArgumentMatchers.same(submitFailure));
    }

    /** Verifies failed candidate close enters stable terminal interception with suppression. */
    @Test
    void checkedPrimeFailureCloseFailureEntersTerminalInterceptionWithSuppression() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
        NativePresentationRuntimeException submitFailure = runtimeFailure("primeSubmit");
        NativePresentationRuntimeException closeFailure = runtimeFailure("candidateClose");
        runtime.m_submit_failure = submitFailure;
        runtime.m_close_failure = closeFailure;
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);

        assertTrue(coordinator.configure(readyInputs(800, 600)));

        assertSame(submitFailure, closeFailure.getSuppressed()[0]);
        assertTrue(coordinator.isTakenOver());
        assertFalse(coordinator.requiresReconfiguration());
        assertEquals(1, runtimeFactory.m_create_count);
        assertEquals(1, runtime.m_close_count);
        verify(logger).error(any(String.class), org.mockito.ArgumentMatchers.same(closeFailure));

        assertTrue(coordinator.configure(readyInputs(1024, 768)));
        assertFalse(coordinator.requiresReconfiguration());
        assertEquals(1, runtimeFactory.m_create_count);
        assertEquals(1, runtime.m_close_count);
        verify(logger, times(1)).error(any(String.class), any(Throwable.class));

        assertDoesNotThrow(coordinator::close);
        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
    }

    /** Verifies suboptimal prime status commits takeover while requesting reconfiguration. */
    @Test
    void suboptimalPrimeCommitsAndRequestsReconfiguration() {
        for (boolean isBeginSuboptimal : List.of(true, false)) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            RecordingRuntime runtime = new RecordingRuntime("candidate", runtimeFactory.m_events);
            runtime.m_begin_status = isBeginSuboptimal
                ? PresentationFrameStatus.SUBOPTIMAL : PresentationFrameStatus.SUCCESS;
            runtime.m_submit_status = isBeginSuboptimal
                ? PresentationFrameStatus.SUCCESS : PresentationFrameStatus.SUBOPTIMAL;
            runtimeFactory.m_next_runtime = runtime;
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

            assertTrue(coordinator.configure(readyInputs(800, 600)));

            assertTrue(coordinator.isTakenOver());
            assertTrue(coordinator.requiresReconfiguration());
        }
    }

    /** Verifies resize drains the old generation before replacement creation. */
    @Test
    void resizeClosesOldRuntimeBeforeCreatingReplacement() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        runtimeFactory.m_next_runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtimeFactory.m_next_runtime = new RecordingRuntime("second", runtimeFactory.m_events);

        assertTrue(coordinator.configure(readyInputs(1024, 768)));

        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first",
            "close:first", "create:second", "begin:second:1024x768", "submit:second"),
            runtimeFactory.m_events);
        assertTrue(coordinator.isTakenOver());
    }

    /** Verifies resize candidate rejection permits vanilla only after the old runtime closes. */
    @Test
    void resizePrimeFailureClosesOldAndCandidateBeforeReturningFalse() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime firstRuntime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = firstRuntime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        RecordingRuntime secondRuntime = new RecordingRuntime("second", runtimeFactory.m_events);
        secondRuntime.m_submit_status = PresentationFrameStatus.RECREATE_REQUIRED;
        runtimeFactory.m_next_runtime = secondRuntime;

        assertFalse(coordinator.configure(readyInputs(1024, 768)));

        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first",
            "close:first", "create:second", "begin:second:1024x768", "submit:second",
            "close:second"), runtimeFactory.m_events);
        assertEquals(1, firstRuntime.m_close_count);
        assertEquals(1, secondRuntime.m_close_count);
        assertFalse(coordinator.isTakenOver());

        runtimeFactory.m_next_runtime =
            new RecordingRuntime("third", runtimeFactory.m_events);
        assertFalse(coordinator.configure(readyInputs(1280, 720)));
        assertEquals(2, runtimeFactory.m_create_count);
    }

    /** Verifies failed replacement leaves configure in the vanilla generation state. */
    @Test
    void replacementFailureReturnsFalseAfterEndingOldTakeover() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        runtimeFactory.m_next_runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtimeFactory.m_creation_failure = runtimeFailure("replacement");

        assertFalse(coordinator.configure(readyInputs(1024, 768)));

        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first",
            "close:first", "create:failure"),
            runtimeFactory.m_events);
        assertFalse(coordinator.isTakenOver());
        assertDoesNotThrow(coordinator::beginFrame);
        assertDoesNotThrow(coordinator::presentFrame);
        assertFalse(coordinator.configure(readyInputs(1280, 720)));
        assertEquals(2, runtimeFactory.m_create_count);
    }

    /** Verifies successful frame operations occur in exact order with the fixed clear color. */
    @Test
    void successfulBeginThenPresentUsesExactFixedClearColor() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        coordinator.presentFrame();

        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first",
            "begin:first:800x600", "submit:first"),
            runtimeFactory.m_events);
        assertEquals(0.08f, runtime.m_clear_red);
        assertEquals(0.72f, runtime.m_clear_green);
        assertEquals(0.93f, runtime.m_clear_blue);
        assertFalse(coordinator.requiresReconfiguration());
    }

    /** Verifies presentation without a successful begin never submits to Core. */
    @Test
    void presentBeforeBeginDoesNotSubmit() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.presentFrame();

        assertEquals(1, runtime.m_present_count);
    }

    /** Verifies suboptimal acquisition remains open and requests a later reconfiguration. */
    @Test
    void suboptimalBeginStillPresentsAndRequestsReconfiguration() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtime.m_begin_status = PresentationFrameStatus.SUBOPTIMAL;
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        coordinator.presentFrame();

        assertEquals(2, runtime.m_present_count);
        assertTrue(coordinator.requiresReconfiguration());
    }

    /** Verifies unavailable and recreate acquisition statuses never submit. */
    @Test
    void unavailableOrRecreateBeginDoesNotPresent() {
        for (PresentationFrameStatus beginStatus : List.of(
            PresentationFrameStatus.SURFACE_UNAVAILABLE,
            PresentationFrameStatus.RECREATE_REQUIRED)) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
            runtimeFactory.m_next_runtime = runtime;
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
            assertTrue(coordinator.configure(readyInputs(800, 600)));
            runtime.m_begin_status = beginStatus;

            coordinator.beginFrame();
            coordinator.presentFrame();

            assertEquals(1, runtime.m_present_count);
            assertTrue(coordinator.requiresReconfiguration());
            assertTrue(coordinator.isTakenOver());
        }
    }

    /** Verifies every non-success submit status requests reconfiguration. */
    @Test
    void nonSuccessSubmitStatusRequestsReconfiguration() {
        for (PresentationFrameStatus submitStatus : List.of(
            PresentationFrameStatus.SUBOPTIMAL,
            PresentationFrameStatus.RECREATE_REQUIRED,
            PresentationFrameStatus.SURFACE_UNAVAILABLE)) {
            RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
            RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
            runtimeFactory.m_next_runtime = runtime;
            PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
            assertTrue(coordinator.configure(readyInputs(800, 600)));
            runtime.m_submit_status = submitStatus;

            coordinator.beginFrame();
            coordinator.presentFrame();

            assertTrue(coordinator.requiresReconfiguration());
        }
    }

    /** Verifies fatal begin state makes no further Native calls before delayed fallback drains. */
    @Test
    void checkedBeginFailureStopsNativeCallsUntilConfigureDrainsRuntime() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException beginFailure = runtimeFailure("begin");
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_begin_failure = beginFailure;

        assertDoesNotThrow(coordinator::beginFrame);

        assertTrue(coordinator.isTakenOver());
        assertTrue(coordinator.requiresReconfiguration());
        assertEquals(0, runtime.m_close_count);
        assertEquals(2, runtime.m_begin_count);
        assertEquals(1, runtime.m_present_count);

        assertDoesNotThrow(coordinator::beginFrame);
        assertDoesNotThrow(coordinator::presentFrame);
        assertDoesNotThrow(coordinator::beginFrame);
        assertDoesNotThrow(coordinator::presentFrame);

        assertEquals(2, runtime.m_begin_count);
        assertEquals(1, runtime.m_present_count);
        verify(logger, times(1)).error(any(String.class), any(Throwable.class));
        assertTrue(coordinator.isTakenOver());
        assertFalse(coordinator.configure(readyInputs(1024, 768)));
        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
        assertEquals(1, runtimeFactory.m_create_count);
    }

    /** Verifies fatal submit state makes no further Native calls before delayed fallback drains. */
    @Test
    void checkedSubmitFailureStopsNativeCallsUntilConfigureDrainsRuntime() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException submitFailure = runtimeFailure("submit");
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_submit_failure = submitFailure;
        coordinator.beginFrame();

        assertDoesNotThrow(coordinator::presentFrame);

        assertTrue(coordinator.isTakenOver());
        assertTrue(coordinator.requiresReconfiguration());
        assertEquals(2, runtime.m_present_count);
        assertEquals(0, runtime.m_close_count);
        assertEquals(2, runtime.m_begin_count);

        coordinator.beginFrame();
        coordinator.presentFrame();
        coordinator.beginFrame();
        coordinator.presentFrame();

        assertEquals(2, runtime.m_begin_count);
        assertEquals(2, runtime.m_present_count);
        verify(logger, times(1)).error(any(String.class), any(Throwable.class));
        assertFalse(coordinator.configure(readyInputs(1024, 768)));
        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
    }

    /** Verifies delayed fallback attaches and separately reports a runtime close failure. */
    @Test
    void delayedFallbackAttachesAndReportsCloseFailure() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException beginFailure = runtimeFailure("begin");
        NativePresentationRuntimeException closeFailure = runtimeFailure("close");
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_begin_failure = beginFailure;
        runtime.m_close_failure = closeFailure;

        coordinator.beginFrame();
        assertTrue(coordinator.configure(readyInputs(1024, 768)));

        assertEquals(1, runtime.m_close_count);
        assertSame(beginFailure, closeFailure.getSuppressed()[0]);
        assertEquals(0, beginFailure.getSuppressed().length);
        assertTrue(coordinator.isTakenOver());
        assertEquals(1, runtimeFactory.m_create_count);
        verify(logger).error(any(String.class),
            org.mockito.ArgumentMatchers.same(closeFailure));
        verify(logger, times(2)).error(any(String.class), any(Throwable.class));
    }

    /** Verifies identical frame and close failures never trigger Java self-suppression. */
    @Test
    void identicalFrameAndConfigureCloseFailureAvoidsSelfSuppression() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException sharedFailure = runtimeFailure("shared");
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_begin_failure = sharedFailure;
        runtime.m_close_failure = sharedFailure;
        coordinator.beginFrame();

        assertDoesNotThrow(() -> assertTrue(coordinator.configure(readyInputs(1024, 768))));

        assertEquals(0, sharedFailure.getSuppressed().length);
        assertTrue(coordinator.isTakenOver());
    }

    /** Verifies resize close failure preserves interception and never creates a second swapchain. */
    @Test
    void resizeCloseFailureEntersTerminalInterceptionWithoutReplacementCreation() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_close_failure = runtimeFailure("close");
        runtimeFactory.m_next_runtime = new RecordingRuntime("second", runtimeFactory.m_events);

        assertTrue(coordinator.configure(readyInputs(1024, 768)));

        assertTrue(coordinator.isTakenOver());
        assertFalse(coordinator.requiresReconfiguration());
        assertEquals(1, runtimeFactory.m_create_count);
        assertEquals(List.of("create:first", "begin:first:800x600", "submit:first",
            "close:first"), runtimeFactory.m_events);
        verify(logger, times(1)).error(any(String.class), any(Throwable.class));

        assertTrue(coordinator.configure(readyInputs(1280, 720)));
        assertFalse(coordinator.requiresReconfiguration());
        assertEquals(1, runtimeFactory.m_create_count);
        assertEquals(1, runtime.m_close_count);
        verify(logger, times(1)).error(any(String.class), any(Throwable.class));

        assertDoesNotThrow(coordinator::close);
        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
    }

    /** Verifies successful explicit close releases the runtime exactly once. */
    @Test
    void successfulCloseIsIdempotentAndClosesRuntimeExactlyOnce() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.close();
        coordinator.close();

        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
    }

    /** Verifies explicit close failure finalizes ownership and remains idempotent. */
    @Test
    void explicitCloseFailureFinalizesOwnershipAndRemainsIdempotent() {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException beginFailure = runtimeFailure("begin");
        NativePresentationRuntimeException closeFailure = runtimeFailure("close");
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));
        runtime.m_begin_failure = beginFailure;
        runtime.m_close_failure = closeFailure;
        coordinator.beginFrame();

        assertSame(closeFailure, assertThrows(
            NativePresentationRuntimeException.class, coordinator::close));
        assertEquals(1, runtime.m_close_count);

        assertDoesNotThrow(coordinator::close);
        assertDoesNotThrow(coordinator::close);

        assertSame(beginFailure, closeFailure.getSuppressed()[0]);
        assertEquals(0, beginFailure.getSuppressed().length);
        assertEquals(1, runtime.m_close_count);
        assertFalse(coordinator.isTakenOver());
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies the acquired swapchain image is reported only while a healthy frame is open.
     */
    @Test
    void acquiredFrameImageIsReportedOnlyForAnOpenFrame() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        assertNull(coordinator.acquiredFrameImage());
        assertEquals(0, runtime.m_acquired_image_count);

        coordinator.beginFrame();
        PresentationAcquiredImage acquiredImage = coordinator.acquiredFrameImage();

        assertEquals(1, runtime.m_acquired_image_count);
        assertEquals(new PresentationAcquiredImage(0x6002L, 2, 800, 600, 2), acquiredImage);
        coordinator.close();
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies a rendered frame is presented through its declared source layout instead of a clear.
     */
    @Test
    void renderedFrameIsPresentedWithItsDeclaredSourceLayout() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        assertFalse(coordinator.hasRenderedFrame());
        coordinator.markFrameRendered();
        assertTrue(coordinator.hasRenderedFrame());

        coordinator.presentRenderedFrame(2);

        assertEquals(1, runtime.m_rendered_present_count);
        assertEquals(2, runtime.m_rendered_source_layout);
        assertEquals(1, runtime.m_present_count);
        assertFalse(coordinator.hasRenderedFrame());
        assertFalse(coordinator.requiresReconfiguration());

        /* The frame is closed, so a second present stays a no-op. */
        coordinator.presentRenderedFrame(2);
        assertEquals(1, runtime.m_rendered_present_count);
        coordinator.close();
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies the rendered path is inert without a takeover or without an open frame.
     */
    @Test
    void renderedFramePathIsInertWithoutATakeoverOrOpenFrame() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);

        assertNull(coordinator.acquiredFrameImage());
        coordinator.markFrameRendered();
        assertFalse(coordinator.hasRenderedFrame());
        coordinator.presentRenderedFrame(2);

        assertTrue(coordinator.configure(readyInputs(800, 600)));
        /* Taken over, but the priming frame is already consumed. */
        coordinator.markFrameRendered();
        assertFalse(coordinator.hasRenderedFrame());

        assertEquals(0, runtime.m_acquired_image_count);
        assertEquals(0, runtime.m_rendered_present_count);
        coordinator.close();
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies a non-success rendered present requests a configure transition.
     */
    @Test
    void renderedPresentStatusOtherThanSuccessRequestsReconfiguration() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtime.m_rendered_present_status = PresentationFrameStatus.SUBOPTIMAL;
        runtimeFactory.m_next_runtime = runtime;
        PresentationTakeoverCoordinator coordinator = createCoordinator(runtimeFactory);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        coordinator.markFrameRendered();
        coordinator.presentRenderedFrame(2);

        assertTrue(coordinator.requiresReconfiguration());
        assertTrue(coordinator.isTakenOver());
        coordinator.close();
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies a checked rendered-present failure degrades the generation without throwing.
     */
    @Test
    void renderedPresentFailureDegradesTheGeneration() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        NativePresentationRuntimeException presentFailure = new NativePresentationRuntimeException(
            "present", "barriEwwSubmitAndPresentRenderedFrameVersion1", 3, -1);
        runtime.m_rendered_present_failure = presentFailure;
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        coordinator.markFrameRendered();
        assertDoesNotThrow(() -> coordinator.presentRenderedFrame(2));

        assertTrue(coordinator.isTakenOver());
        assertFalse(coordinator.hasRenderedFrame());
        verify(logger).error(any(String.class),
            any(NativePresentationRuntimeException.class));
        coordinator.close();
    }

    /**
     * @note ThreadSafety: Confined to the invoking test thread.
     * Verifies a checked acquired-image failure degrades the generation without throwing.
     */
    @Test
    void acquiredImageFailureDegradesTheGeneration() throws Exception {
        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        RecordingRuntime runtime = new RecordingRuntime("first", runtimeFactory.m_events);
        runtime.m_acquired_image_failure = new NativePresentationRuntimeException(
            "acquired", "barriEwwAcquiredPresentationImageVersion1", 3, -1);
        runtimeFactory.m_next_runtime = runtime;
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);
        assertTrue(coordinator.configure(readyInputs(800, 600)));

        coordinator.beginFrame();
        assertNull(coordinator.acquiredFrameImage());
        assertFalse(coordinator.hasRenderedFrame());

        /* A fatal generation reports nothing further and keeps presenting its last image. */
        assertNull(coordinator.acquiredFrameImage());
        assertEquals(1, runtime.m_acquired_image_count);
        verify(logger).error(any(String.class),
            any(NativePresentationRuntimeException.class));
        coordinator.close();
    }

    /** Verifies the Core adapter delegates semantic statuses and close without remapping. */
    @Test
    void coreRuntimeAdapterDelegatesNativeRuntime() throws Exception {
        NativePresentationRuntime nativeRuntime = mock(NativePresentationRuntime.class);
        when(nativeRuntime.beginFrameStatus(800, 600))
            .thenReturn(PresentationFrameStatus.SUBOPTIMAL);
        when(nativeRuntime.submitAndPresentClearFrame(0.08f, 0.72f, 0.93f))
            .thenReturn(PresentationFrameStatus.RECREATE_REQUIRED);
        when(nativeRuntime.acquiredImage())
            .thenReturn(new PresentationAcquiredImage(0x6001L, 1, 800, 600, 1));
        when(nativeRuntime.submitAndPresentRenderedFrame(2))
            .thenReturn(PresentationFrameStatus.SUBOPTIMAL);
        CorePresentationRuntime runtime = new CorePresentationRuntime(nativeRuntime);

        assertSame(PresentationFrameStatus.SUBOPTIMAL, runtime.beginFrameStatus(800, 600));
        assertSame(PresentationFrameStatus.RECREATE_REQUIRED,
            runtime.submitAndPresentClearFrame(0.08f, 0.72f, 0.93f));
        assertEquals(new PresentationAcquiredImage(0x6001L, 1, 800, 600, 1),
            runtime.acquiredImage());
        assertSame(PresentationFrameStatus.SUBOPTIMAL,
            runtime.submitAndPresentRenderedFrame(2));
        runtime.close();

        verify(nativeRuntime).close();
    }

    /** Verifies the Core factory owns a normalized absolute path and forwards exact creation data. */
    @Test
    void coreRuntimeFactoryUsesAbsoluteOwnedLibraryPath() throws Exception {
        Path relativeLibraryPath = Path.of("native", "BarriEwwNativeFfm.dll");
        Path expectedLibraryPath = relativeLibraryPath.toAbsolutePath().normalize();
        NativePresentationRuntime nativeRuntime = mock(NativePresentationRuntime.class);
        try (MockedStatic<NativePresentationRuntime> nativeRuntimeCreation =
                 mockStatic(NativePresentationRuntime.class)) {
            nativeRuntimeCreation.when(() -> NativePresentationRuntime.create(
                expectedLibraryPath, m_bootstrap_handles, 800, 600, 2)).thenReturn(nativeRuntime);
            CorePresentationRuntimeFactory runtimeFactory =
                new CorePresentationRuntimeFactory(relativeLibraryPath);

            PresentationRuntime runtime = runtimeFactory.create(
                m_bootstrap_handles, 800, 600, 2);

            assertTrue(runtime instanceof CorePresentationRuntime);
            nativeRuntimeCreation.verify(() -> NativePresentationRuntime.create(
                expectedLibraryPath, m_bootstrap_handles, 800, 600, 2));
        }
    }

    /** Verifies a checked library-loading creation failure disables future takeover attempts. */
    @Test
    void libraryLoadingFailureDisablesFutureTakeoverAttempts() {        RecordingRuntimeFactory runtimeFactory = new RecordingRuntimeFactory();
        runtimeFactory.m_loading_failure = new NativeLibraryLoadingException(
            "loading", Path.of("missing").toAbsolutePath(), "symbol", null);
        Logger logger = mock(Logger.class);
        PresentationTakeoverCoordinator coordinator =
            new PresentationTakeoverCoordinator(runtimeFactory, logger);

        assertFalse(coordinator.configure(readyInputs(800, 600)));
        assertFalse(coordinator.configure(readyInputs(1024, 768)));

        assertEquals(1, runtimeFactory.m_create_count);
        verify(logger).error(any(String.class), any(NativeLibraryLoadingException.class));
    }

    /**
     * @note ThreadSafety: Concurrency-safe immutable test-value creation.
     * Creates ready immutable generation inputs with the shared test handles.
     *
     * @param int framebufferWidth Positive test framebuffer width
     * @param int framebufferHeight Positive test framebuffer height
     * @return PresentationGenerationInputs Ready immutable test inputs
     * @warning MemoryOwnership: Shared primitive handle values remain borrowed test data.
     */
    private static PresentationGenerationInputs readyInputs(
        int framebufferWidth,
        int framebufferHeight) {
        return new PresentationGenerationInputs(
            m_bootstrap_handles, framebufferWidth, framebufferHeight, true, true);
    }

    /**
     * @note ThreadSafety: The returned coordinator is confined to the invoking test thread.
     * Creates a coordinator with a recording factory and an isolated logger.
     *
     * @param RecordingRuntimeFactory runtimeFactory Test-owned recording factory
     * @return PresentationTakeoverCoordinator Thread-confined test coordinator
     * @warning MemoryOwnership: Runtime ownership transfers to the returned coordinator on create.
     */
    private static PresentationTakeoverCoordinator createCoordinator(
        RecordingRuntimeFactory runtimeFactory) {
        return new PresentationTakeoverCoordinator(runtimeFactory, mock(Logger.class));
    }

    /**
     * @note ThreadSafety: Concurrency-safe immutable checked-failure creation.
     * Creates a checked presentation failure with stable test context.
     *
     * @param String operationName Semantic test operation name
     * @return NativePresentationRuntimeException Checked failure carrying stable test context
     */
    private static NativePresentationRuntimeException runtimeFailure(String operationName) {
        return new NativePresentationRuntimeException(
            operationName, operationName + "Symbol", 7, -4);
    }

    /** Records factory calls and allows each test to select its next outcome. */
    private static final class RecordingRuntimeFactory implements PresentationRuntimeFactory {
        private final List<String> m_events = new ArrayList<>();
        private RecordingRuntime m_next_runtime;
        private NativeLibraryLoadingException m_loading_failure;
        private NativePresentationRuntimeException m_creation_failure;
        private PresentationBootstrapHandles m_bootstrap_handles;
        private int m_create_count;
        private int m_frames_in_flight_count;

        /**
         * @note ThreadSafety: Confined to the invoking test thread.
         * Records exact creation data and returns or throws the configured outcome.
         *
         * @param PresentationBootstrapHandles bootstrapHandles Borrowed test handles
         * @param int framebufferWidth Test framebuffer width
         * @param int framebufferHeight Test framebuffer height
         * @param int framesInFlightCount Requested frame-slot count
         * @return PresentationRuntime Configured fake runtime
         * @throws NativeLibraryLoadingException Configured checked loading failure
         * @throws NativePresentationRuntimeException Configured checked runtime failure
         * @warning MemoryOwnership: Returned fake runtime ownership transfers to the coordinator.
         */
        @Override
        public PresentationRuntime create(
            PresentationBootstrapHandles bootstrapHandles,
            int framebufferWidth,
            int framebufferHeight,
            int framesInFlightCount)
            throws NativeLibraryLoadingException, NativePresentationRuntimeException {
            m_create_count++;
            m_bootstrap_handles = bootstrapHandles;
            m_frames_in_flight_count = framesInFlightCount;
            if (m_loading_failure != null) {
                m_events.add("create:failure");
                throw m_loading_failure;
            }
            if (m_creation_failure != null) {
                m_events.add("create:failure");
                throw m_creation_failure;
            }
            m_events.add("create:" + m_next_runtime.m_name);
            return m_next_runtime;
        }
    }

    /** Records frame and close calls while exposing configurable semantic outcomes. */
    private static final class RecordingRuntime implements PresentationRuntime {
        private final String m_name;
        private final List<String> m_events;
        private PresentationFrameStatus m_begin_status = PresentationFrameStatus.SUCCESS;
        private PresentationFrameStatus m_submit_status = PresentationFrameStatus.SUCCESS;
        private NativePresentationRuntimeException m_begin_failure;
        private NativePresentationRuntimeException m_submit_failure;
        private NativePresentationRuntimeException m_close_failure;
        private PresentationAcquiredImage m_acquired_image =
            new PresentationAcquiredImage(0x6002L, 2, 800, 600, 2);
        private NativePresentationRuntimeException m_acquired_image_failure;
        private PresentationFrameStatus m_rendered_present_status =
            PresentationFrameStatus.SUCCESS;
        private NativePresentationRuntimeException m_rendered_present_failure;
        private int m_begin_count;
        private int m_present_count;
        private int m_close_count;
        private int m_acquired_image_count;
        private int m_rendered_present_count;
        private int m_rendered_source_layout = -1;
        private float m_clear_red;
        private float m_clear_green;
        private float m_clear_blue;

        /**
         * @note ThreadSafety: Construction and use are confined to one test thread.
         * Creates one named fake sharing the factory event sequence.
         *
         * @param String name Semantic runtime generation name
         * @param List<String> events Shared ordered event recorder
         * @warning MemoryOwnership: The fake borrows the test-owned event list.
         */
        private RecordingRuntime(String name, List<String> events) {
            m_name = name;
            m_events = events;
        }

        /**
         * @note ThreadSafety: Confined to the invoking test thread.
         * Records acquisition and returns or throws the configured outcome.
         *
         * @param int framebufferWidth Test framebuffer width
         * @param int framebufferHeight Test framebuffer height
         * @return PresentationFrameStatus Configured semantic acquisition status
         * @throws NativePresentationRuntimeException Configured checked acquisition failure
         * @warning MemoryOwnership: Records primitive values and transfers no ownership.
         */
        @Override
        public PresentationFrameStatus beginFrameStatus(
            int framebufferWidth,
            int framebufferHeight) throws NativePresentationRuntimeException {
            m_events.add("begin:" + m_name + ":" + framebufferWidth + "x" + framebufferHeight);
            m_begin_count++;
            if (m_begin_failure != null) {
                throw m_begin_failure;
            }
            return m_begin_status;
        }

        /**
         * @note ThreadSafety: Confined to the invoking test thread.
         * Records the exact clear channels and returns or throws the configured outcome.
         *
         * @param float clearRed Clear color red channel
         * @param float clearGreen Clear color green channel
         * @param float clearBlue Clear color blue channel
         * @return PresentationFrameStatus Configured semantic submit status
         * @throws NativePresentationRuntimeException Configured checked submission failure
         * @warning MemoryOwnership: Records primitive values and transfers no ownership.
         */
        @Override
        public PresentationFrameStatus submitAndPresentClearFrame(
            float clearRed,
            float clearGreen,
            float clearBlue) throws NativePresentationRuntimeException {
            m_events.add("submit:" + m_name);
            m_present_count++;
            m_clear_red = clearRed;
            m_clear_green = clearGreen;
            m_clear_blue = clearBlue;
            if (m_submit_failure != null) {
                throw m_submit_failure;
            }
            return m_submit_status;
        }

        /**
         * @note ThreadSafety: Confined to the invoking test thread.
         * Records the acquired-image report and returns or throws the configured outcome.
         *
         * @return PresentationAcquiredImage Configured acquired image, or an absent value
         * @throws NativePresentationRuntimeException Configured checked report failure
         * @warning MemoryOwnership: Records no ownership and returns a test-owned value.
         */
        @Override
        public PresentationAcquiredImage acquiredImage()
                throws NativePresentationRuntimeException {
            m_events.add("acquired:" + m_name);
            m_acquired_image_count++;
            if (m_acquired_image_failure != null) {
                throw m_acquired_image_failure;
            }
            return m_acquired_image;
        }

        /**
         * @note ThreadSafety: Confined to the invoking test thread.
         * Records the exact rendered-frame layout and returns or throws the configured outcome.
         *
         * @param int sourceLayoutValue Layout the external renderer left the image in
         * @return PresentationFrameStatus Configured semantic submit status
         * @throws NativePresentationRuntimeException Configured checked submission failure
         * @warning MemoryOwnership: Records primitive values and transfers no ownership.
         */
        @Override
        public PresentationFrameStatus submitAndPresentRenderedFrame(int sourceLayoutValue)
                throws NativePresentationRuntimeException {
            m_events.add("present-rendered:" + m_name + ":" + sourceLayoutValue);
            m_rendered_present_count++;
            m_rendered_source_layout = sourceLayoutValue;
            if (m_rendered_present_failure != null) {
                throw m_rendered_present_failure;
            }
            return m_rendered_present_status;
        }

        /** Records one idempotence-sensitive close attempt and optionally fails. */
        @Override
        public void close() throws NativePresentationRuntimeException {
            m_events.add("close:" + m_name);
            m_close_count++;
            if (m_close_failure != null) {
                throw m_close_failure;
            }
        }
    }
}
