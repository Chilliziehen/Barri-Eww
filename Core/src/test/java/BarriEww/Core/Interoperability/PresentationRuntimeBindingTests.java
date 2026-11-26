package BarriEww.Core.Interoperability;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: JUnit creates a fresh instance per test method; no shared state.
 * Covers presentation runtime binding argument validation that needs no live library.
 */
class PresentationRuntimeBindingTests {

    @Test
    void submitAndPresentClearFrameSymbolNameMatchesVersionOneContract() {
        assertEquals("barriEwwSubmitAndPresentClearFrameVersion1",
                NativePresentationRuntime.m_submit_and_present_clear_frame_symbol_name);
    }

    @Test
    void createRejectsARelativeLibraryPath() {
        PresentationBootstrapHandles handles = new PresentationBootstrapHandles(
                1L, 2L, 3L, 4L, 5L, 5L, 0, 0);
        NativeLibraryLoadingException loadingException = assertThrows(
                NativeLibraryLoadingException.class,
                () -> NativePresentationRuntime.create(Path.of("BarriEwwNativeFfm"), handles,
                        1280, 720, 2));
        assertEquals(NativePresentationRuntime.m_create_symbol_name,
                loadingException.nativeSymbolName());
    }

    @Test
    void closeFinalizesOwnershipAfterOperationFailureWithoutRetry() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        DestroyAttemptObserver destroyAttemptObserver = new DestroyAttemptObserver(false, 4);
        MethodHandle destroyHandle = MethodHandles.lookup().findVirtual(
                DestroyAttemptObserver.class, "destroy",
                MethodType.methodType(int.class, long.class)).bindTo(destroyAttemptObserver);
        NativePresentationRuntime runtime = createRuntimeForCloseTest(
                libraryArena, destroyHandle);

        NativePresentationRuntimeException runtimeException = assertThrows(
                NativePresentationRuntimeException.class, runtime::close);

        assertEquals(NativePresentationRuntime.m_destroy_symbol_name,
                runtimeException.nativeSymbolName());
        assertEquals(4, runtimeException.operationResultCode());
        assertEquals(0, runtimeException.vulkanResult());
        assertFalse(libraryArena.scope().isAlive());
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
        assertEquals(0L, destroyAttemptObserver.m_runtime_address);

        assertDoesNotThrow(runtime::close);
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
    }

    @Test
    void closeFinalizesOwnershipAfterInvocationFailureWithoutRetry() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        DestroyAttemptObserver destroyAttemptObserver = new DestroyAttemptObserver(true, 0);
        MethodHandle destroyHandle = MethodHandles.lookup().findVirtual(
                DestroyAttemptObserver.class, "destroy",
                MethodType.methodType(int.class, long.class)).bindTo(destroyAttemptObserver);
        NativePresentationRuntime runtime = createRuntimeForCloseTest(
                libraryArena, destroyHandle);

        NativePresentationRuntimeException runtimeException = assertThrows(
                NativePresentationRuntimeException.class, runtime::close);

        assertEquals(NativePresentationRuntime.m_destroy_symbol_name,
                runtimeException.nativeSymbolName());
        assertEquals(-1, runtimeException.operationResultCode());
        assertEquals(0, runtimeException.vulkanResult());
        assertTrue(runtimeException.getMessage().contains("Injected destroy failure"));
        assertFalse(libraryArena.scope().isAlive());
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
        assertEquals(0L, destroyAttemptObserver.m_runtime_address);

        assertDoesNotThrow(runtime::close);
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
    }

    @Test
    void closeFinalizesOwnershipAfterSuccessWithoutRetry() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        DestroyAttemptObserver destroyAttemptObserver = new DestroyAttemptObserver(false, 0);
        MethodHandle destroyHandle = MethodHandles.lookup().findVirtual(
                DestroyAttemptObserver.class, "destroy",
                MethodType.methodType(int.class, long.class)).bindTo(destroyAttemptObserver);
        NativePresentationRuntime runtime = createRuntimeForCloseTest(
                libraryArena, destroyHandle);

        assertDoesNotThrow(runtime::close);

        assertFalse(libraryArena.scope().isAlive());
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
        assertEquals(0L, destroyAttemptObserver.m_runtime_address);
        assertDoesNotThrow(runtime::close);
        assertEquals(1, destroyAttemptObserver.m_invocation_count);
    }

    @Test
    void publicFramePathsDecodeJavaOnlyBoundaryResults() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        MethodHandles.Lookup methodLookup = MethodHandles.lookup();
        MethodHandle destroyHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "destroySuccessfully",
                MethodType.methodType(int.class, long.class));
        MethodHandle beginHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "beginFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, int.class,
                        MemorySegment.class, MemorySegment.class));
        MethodHandle submitHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "submitFrameSuccessfully",
                MethodType.methodType(int.class, long.class, long.class, MemorySegment.class));
        MethodHandle presentClearHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "presentClearFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, int.class, float.class,
                        float.class, float.class, MemorySegment.class, MemorySegment.class,
                        MemorySegment.class));
        MethodHandle submitAndPresentClearFrameHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "submitAndPresentClearFrameSuccessfully",
                MethodType.methodType(int.class, long.class, float.class, float.class,
                        float.class, MemorySegment.class));
        MethodHandle acquiredImageHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "acquiredImageSuccessfully",
                MethodType.methodType(int.class, long.class, MemorySegment.class));
        MethodHandle submitAndPresentRenderedFrameHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class,
                "submitAndPresentRenderedFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, MemorySegment.class));
        NativePresentationRuntime runtime = createRuntimeForInvocationTest(libraryArena,
                destroyHandle, beginHandle, submitHandle, presentClearHandle,
                submitAndPresentClearFrameHandle, acquiredImageHandle,
                submitAndPresentRenderedFrameHandle);

        assertEquals(PresentationFrameStatus.SUBOPTIMAL, runtime.beginFrameStatus(1280, 720));
        PresentationBeginFrame beginFrame = runtime.beginFrame(1280, 720);
        assertEquals(PresentationFrameStatus.SUBOPTIMAL, beginFrame.status());
        assertEquals(1, beginFrame.frameSlotIndex());
        assertEquals(2, beginFrame.imageIndex());
        assertEquals(3L, beginFrame.frameSequence());
        assertEquals(4L, beginFrame.swapchainGeneration());
        assertTrue(beginFrame.priorMetrics().isEmpty());
        assertEquals(PresentationFrameStatus.RECREATE_REQUIRED,
                runtime.submitAndPresentFrame(0L));
        assertEquals(PresentationFrameStatus.SUCCESS,
                runtime.submitAndPresentClearFrame(0.1f, 0.2f, 0.3f));
        PresentationClearFrame clearFrame = runtime.presentClearFrame(
                1280, 720, 0.1f, 0.2f, 0.3f);
        assertEquals(PresentationFrameStatus.SURFACE_UNAVAILABLE, clearFrame.beginStatus());
        assertEquals(PresentationFrameStatus.SUBOPTIMAL, clearFrame.submitStatus());
        assertEquals(37, runtime.selectedFormatValue());
        assertEquals(1, runtime.selectedPresentModeValue());
        assertEquals(0, runtime.selectedSharingModeValue());
        assertEquals(3, runtime.swapchainImageCount());
        PresentationAcquiredImage acquiredImage = runtime.acquiredImage();
        assertEquals(0x6002L, acquiredImage.imageHandle());
        assertEquals(2, acquiredImage.imageIndex());
        assertEquals(1280, acquiredImage.width());
        assertEquals(720, acquiredImage.height());
        assertEquals(2, acquiredImage.formatValue());
        assertEquals(PresentationFrameStatus.SUCCESS,
                runtime.submitAndPresentRenderedFrame(2));
        runtime.close();
        assertFalse(libraryArena.scope().isAlive());
    }

    @Test
    void repeatedStatusCallsReuseIdenticalOutputSegments() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        FrameInvocationObserver invocationObserver = new FrameInvocationObserver();
        NativePresentationRuntime runtime = createRuntimeForFrameObservationTest(
                libraryArena, invocationObserver);

        runtime.beginFrameStatus(1280, 720);
        runtime.beginFrameStatus(1280, 720);
        runtime.submitAndPresentClearFrame(0.1f, 0.2f, 0.3f);
        runtime.submitAndPresentClearFrame(0.1f, 0.2f, 0.3f);

        assertTrue(invocationObserver.m_first_begin_result_address != 0L);
        assertTrue(invocationObserver.m_first_prior_metrics_address != 0L);
        assertTrue(invocationObserver.m_first_submit_result_address != 0L);
        assertEquals(invocationObserver.m_first_begin_result_address,
                invocationObserver.m_second_begin_result_address);
        assertEquals(invocationObserver.m_first_prior_metrics_address,
                invocationObserver.m_second_prior_metrics_address);
        assertEquals(invocationObserver.m_first_submit_result_address,
                invocationObserver.m_second_submit_result_address);
        runtime.close();
    }

    @Test
    void nativeClearedInvalidMetricsDoNotLeakPriorOptionalValue() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        FrameInvocationObserver invocationObserver = new FrameInvocationObserver();
        invocationObserver.m_should_alternate_metrics_validity = true;
        NativePresentationRuntime runtime = createRuntimeForFrameObservationTest(
                libraryArena, invocationObserver);

        PresentationBeginFrame validMetricsFrame = runtime.beginFrame(1280, 720);
        PresentationBeginFrame invalidMetricsFrame = runtime.beginFrame(1280, 720);

        assertTrue(validMetricsFrame.priorMetrics().isPresent());
        assertEquals(91L, validMetricsFrame.priorMetrics().orElseThrow().frameSequence());
        assertTrue(invalidMetricsFrame.priorMetrics().isEmpty());
        runtime.close();
    }

    @Test
    void operationFailuresReadRawVulkanResultsFromExactOffsets() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        FrameInvocationObserver invocationObserver = new FrameInvocationObserver();
        invocationObserver.m_begin_operation_result = 3;
        NativePresentationRuntime runtime = createRuntimeForFrameObservationTest(
                libraryArena, invocationObserver);

        NativePresentationRuntimeException beginFailure = assertThrows(
                NativePresentationRuntimeException.class,
                () -> runtime.beginFrameStatus(1280, 720));
        assertEquals(3, beginFailure.operationResultCode());
        assertEquals(-1001, beginFailure.vulkanResult());
        assertEquals(NativePresentationRuntime.m_begin_frame_symbol_name,
                beginFailure.nativeSymbolName());

        invocationObserver.m_begin_operation_result = 0;
        invocationObserver.m_submit_and_present_clear_frame_operation_result = 3;
        NativePresentationRuntimeException submitFailure = assertThrows(
                NativePresentationRuntimeException.class,
                () -> runtime.submitAndPresentClearFrame(0.1f, 0.2f, 0.3f));
        assertEquals(3, submitFailure.operationResultCode());
        assertEquals(-1002, submitFailure.vulkanResult());
        assertEquals(NativePresentationRuntime.m_submit_and_present_clear_frame_symbol_name,
                submitFailure.nativeSymbolName());
        runtime.close();
    }

    /** Verifies the new present-path calls translate Java-only invocation failures exactly. */
    @Test
    void acquiredAndRenderedPathsTranslateInvocationFailures() throws Exception {
        Arena libraryArena = Arena.ofConfined();
        MethodHandles.Lookup methodLookup = MethodHandles.lookup();
        MethodHandle destroyHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "destroySuccessfully",
                MethodType.methodType(int.class, long.class));
        MethodHandle beginHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "beginFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, int.class,
                        MemorySegment.class, MemorySegment.class));
        MethodHandle submitHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "submitFrameSuccessfully",
                MethodType.methodType(int.class, long.class, long.class, MemorySegment.class));
        MethodHandle presentClearHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "presentClearFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, int.class, float.class,
                        float.class, float.class, MemorySegment.class, MemorySegment.class,
                        MemorySegment.class));
        MethodHandle submitAndPresentClearFrameHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "submitAndPresentClearFrameSuccessfully",
                MethodType.methodType(int.class, long.class, float.class, float.class,
                        float.class, MemorySegment.class));
        MethodHandle acquiredImageHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "throwingAcquiredImage",
                MethodType.methodType(int.class, long.class, MemorySegment.class));
        MethodHandle renderedHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "throwingRenderedPresent",
                MethodType.methodType(int.class, long.class, int.class, MemorySegment.class));
        NativePresentationRuntime runtime = createRuntimeForInvocationTest(libraryArena,
                destroyHandle, beginHandle, submitHandle, presentClearHandle,
                submitAndPresentClearFrameHandle, acquiredImageHandle, renderedHandle);

        NativePresentationRuntimeException acquiredFailure = assertThrows(
                NativePresentationRuntimeException.class, runtime::acquiredImage);
        assertEquals(NativePresentationRuntime.m_acquired_image_symbol_name,
                acquiredFailure.nativeSymbolName());
        assertEquals(-1, acquiredFailure.operationResultCode());

        NativePresentationRuntimeException presentFailure = assertThrows(
                NativePresentationRuntimeException.class,
                () -> runtime.submitAndPresentRenderedFrame(2));
        assertEquals(NativePresentationRuntime.m_submit_and_present_rendered_frame_symbol_name,
                presentFailure.nativeSymbolName());
        assertEquals(-1, presentFailure.operationResultCode());
        runtime.close();
    }

    @Test
    void missingSymbolFailureNamesExactRequestedSymbol() {        Path nativeLibraryPath = Path.of("missing-presentation-library").toAbsolutePath();
        SymbolLookup missingSymbolLookup = symbolName -> Optional.empty();

        NativeLibraryLoadingException loadingException = assertThrows(
                NativeLibraryLoadingException.class,
                () -> NativePresentationRuntime.findSymbol(missingSymbolLookup,
                        nativeLibraryPath,
                        NativePresentationRuntime.m_submit_and_present_clear_frame_symbol_name));

        assertEquals(nativeLibraryPath, loadingException.nativeLibraryPath());
        assertEquals(NativePresentationRuntime.m_submit_and_present_clear_frame_symbol_name,
                loadingException.nativeSymbolName());
    }

    /**
     * Creates a runtime whose destroy handle executes Java-only test behavior.
     *
     * @param Arena libraryArena Confined Arena owned by the returned test runtime
     * @param MethodHandle destroyHandle Java-only destroy behavior
     * @return NativePresentationRuntime Runtime configured for close testing
     * @throws Exception When reflective constructor access fails
     * @warning MemoryOwnership: The returned runtime owns libraryArena and all allocated test
     *          segments; close releases them. The Java-only MethodHandle owns no native memory.
     */
    private static NativePresentationRuntime createRuntimeForCloseTest(
            Arena libraryArena, MethodHandle destroyHandle) throws Exception {
        return createRuntimeForInvocationTest(libraryArena, destroyHandle, destroyHandle,
                destroyHandle, destroyHandle, destroyHandle, destroyHandle, destroyHandle);
    }

    /**
     * Creates a runtime backed entirely by Java-only invocation handles.
     *
     * @param Arena libraryArena Confined Arena owned by the returned test runtime
     * @param MethodHandle destroyHandle Java-only destroy behavior
     * @param MethodHandle beginHandle Java-only begin-frame behavior
     * @param MethodHandle submitHandle Java-only submit-frame behavior
     * @param MethodHandle presentClearHandle Java-only combined clear-frame behavior
     * @param MethodHandle submitAndPresentClearFrameHandle Java-only clear-submit-and-present
     *        behavior
     * @return NativePresentationRuntime Runtime configured for boundary mapping tests
     * @throws Exception When reflective constructor access fails
     * @warning MemoryOwnership: The returned runtime owns libraryArena and all allocated test
     *          segments. Every MethodHandle invokes Java only and owns no native memory.
     */
    private static NativePresentationRuntime createRuntimeForInvocationTest(
            Arena libraryArena, MethodHandle destroyHandle, MethodHandle beginHandle,
            MethodHandle submitHandle, MethodHandle presentClearHandle,
            MethodHandle submitAndPresentClearFrameHandle, MethodHandle acquiredImageHandle,
            MethodHandle submitAndPresentRenderedFrameHandle) throws Exception {
        Constructor<NativePresentationRuntime> constructor =
                NativePresentationRuntime.class.getDeclaredConstructor(
                        Arena.class, MethodHandle.class, MethodHandle.class, MethodHandle.class,
                        MethodHandle.class, MethodHandle.class, MethodHandle.class,
                        MethodHandle.class, MemorySegment.class, MemorySegment.class,
                        MemorySegment.class, MemorySegment.class, long.class, int.class,
                        int.class, int.class, int.class);
        constructor.setAccessible(true);
        MemorySegment beginResult = libraryArena.allocate(40, 8);
        MemorySegment priorMetrics = libraryArena.allocate(112, 8);
        MemorySegment submitResult = libraryArena.allocate(8, 4);
        MemorySegment acquiredImageResult = libraryArena.allocate(32, 8);
        return constructor.newInstance(libraryArena, destroyHandle, beginHandle, submitHandle,
                presentClearHandle, submitAndPresentClearFrameHandle, acquiredImageHandle,
                submitAndPresentRenderedFrameHandle, beginResult, priorMetrics, submitResult,
                acquiredImageResult, 0L, 37, 1, 0, 3);
    }

    /**
     * Creates a runtime whose begin and clear-submit-and-present handles observe reusable output
     * storage.
     *
     * @param Arena libraryArena Confined Arena owned by the returned test runtime
     * @param FrameInvocationObserver invocationObserver Java-only frame invocation observer
     * @return NativePresentationRuntime Runtime configured for output-storage tests
     * @throws Exception When MethodHandle or reflective constructor access fails
     * @warning MemoryOwnership: The returned runtime owns libraryArena and its test segments;
     *          invocationObserver only records scalar addresses and retains no MemorySegment.
     */
    private static NativePresentationRuntime createRuntimeForFrameObservationTest(
            Arena libraryArena, FrameInvocationObserver invocationObserver) throws Exception {
        MethodHandles.Lookup methodLookup = MethodHandles.lookup();
        MethodHandle destroyHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "destroySuccessfully",
                MethodType.methodType(int.class, long.class));
        MethodHandle beginHandle = methodLookup.findVirtual(
                FrameInvocationObserver.class, "beginFrame",
                MethodType.methodType(int.class, long.class, int.class, int.class,
                        MemorySegment.class, MemorySegment.class)).bindTo(invocationObserver);
        MethodHandle submitHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "submitFrameSuccessfully",
                MethodType.methodType(int.class, long.class, long.class, MemorySegment.class));
        MethodHandle presentClearHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "presentClearFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, int.class, float.class,
                        float.class, float.class, MemorySegment.class, MemorySegment.class,
                        MemorySegment.class));
        MethodHandle submitAndPresentClearFrameHandle = methodLookup.findVirtual(
                FrameInvocationObserver.class, "submitAndPresentClearFrame",
                MethodType.methodType(int.class, long.class, float.class, float.class,
                        float.class, MemorySegment.class)).bindTo(invocationObserver);
        MethodHandle acquiredImageHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class, "acquiredImageSuccessfully",
                MethodType.methodType(int.class, long.class, MemorySegment.class));
        MethodHandle submitAndPresentRenderedFrameHandle = methodLookup.findStatic(
                PresentationRuntimeBindingTests.class,
                "submitAndPresentRenderedFrameSuccessfully",
                MethodType.methodType(int.class, long.class, int.class, MemorySegment.class));
        return createRuntimeForInvocationTest(libraryArena, destroyHandle, beginHandle,
                submitHandle, presentClearHandle, submitAndPresentClearFrameHandle,
                acquiredImageHandle, submitAndPresentRenderedFrameHandle);
    }

    /**
     * Returns a successful Java-only destroy result.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @return int Success operation result
     */
    private static int destroySuccessfully(long runtimeAddress) {
        return runtimeAddress == 0L ? 0 : 1;
    }

    /** Records one deterministic destroy attempt for lifetime-finalization tests. */
    private static final class DestroyAttemptObserver {
        private final boolean m_throws_on_invocation;
        private final int m_operation_result;
        private int m_invocation_count;
        private long m_runtime_address;

        private DestroyAttemptObserver(boolean throwsOnInvocation, int operationResult) {
            m_throws_on_invocation = throwsOnInvocation;
            m_operation_result = operationResult;
        }

        /**
         * Records the runtime identity and returns or throws the configured destroy outcome.
         *
         * @param long runtimeAddress Synthetic runtime value that is never dereferenced
         * @return int Configured operation result when invocation does not throw
         */
        private int destroy(long runtimeAddress) {
            m_invocation_count++;
            m_runtime_address = runtimeAddress;
            if (m_throws_on_invocation) {
                throw new IllegalStateException(
                        "Injected destroy failure at " + runtimeAddress);
            }
            return m_operation_result;
        }
    }

    /**
     * Writes a deterministic begin-frame result through Java-only segments.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param int framebufferWidth Test framebuffer width
     * @param int framebufferHeight Test framebuffer height
     * @param MemorySegment beginResult Writable begin-frame output
     * @param MemorySegment priorMetrics Writable prior-metrics output
     * @return int Success operation result
     * @warning MemoryOwnership: The test runtime owns both segments; this method writes them
     *          synchronously and retains nothing.
     */
    private static int beginFrameSuccessfully(long runtimeAddress, int framebufferWidth,
                                              int framebufferHeight, MemorySegment beginResult,
                                              MemorySegment priorMetrics) {
        beginResult.fill((byte) 0);
        priorMetrics.fill((byte) 0);
        beginResult.set(ValueLayout.JAVA_INT, 0, 3);
        beginResult.set(ValueLayout.JAVA_INT, 4, 1);
        beginResult.set(ValueLayout.JAVA_INT, 8, 2);
        beginResult.set(ValueLayout.JAVA_LONG, 16, 3L);
        beginResult.set(ValueLayout.JAVA_LONG, 24, 4L);
        return runtimeAddress == 0L && framebufferWidth == 1280 && framebufferHeight == 720
                ? 0 : 1;
    }

    /**
     * Writes a deterministic submit-frame result through a Java-only segment.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param long commandBufferHandle Synthetic command buffer value that is never dereferenced
     * @param MemorySegment submitResult Writable submit-frame output
     * @return int Success operation result
     * @warning MemoryOwnership: The test runtime owns submitResult; this method writes it
     *          synchronously and retains nothing.
     */
    private static int submitFrameSuccessfully(long runtimeAddress, long commandBufferHandle,
                                               MemorySegment submitResult) {
        submitResult.fill((byte) 0);
        submitResult.set(ValueLayout.JAVA_INT, 0, 2);
        return runtimeAddress == 0L && commandBufferHandle == 0L ? 0 : 1;
    }

    /**
     * Writes a deterministic clear-submit result through a Java-only segment.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param float clearRed Test red clear channel
     * @param float clearGreen Test green clear channel
     * @param float clearBlue Test blue clear channel
     * @param MemorySegment submitResult Writable submit-frame output
     * @return int Success operation result
     * @warning MemoryOwnership: The test runtime owns submitResult; this method writes it
     *          synchronously and retains nothing.
     */
    private static int submitAndPresentClearFrameSuccessfully(
            long runtimeAddress, float clearRed, float clearGreen, float clearBlue,
            MemorySegment submitResult) {
        submitResult.fill((byte) 0);
        return runtimeAddress == 0L && clearRed == 0.1f && clearGreen == 0.2f
                && clearBlue == 0.3f ? 0 : 1;
    }

    /**
     * Simulates a Java-side acquired-image invocation failure for translation tests.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param MemorySegment acquiredImage Writable acquired-image record
     * @return int Never returns; always throws
     */
    private static int throwingAcquiredImage(long runtimeAddress, MemorySegment acquiredImage) {
        throw new IllegalStateException("Injected acquired-image failure at " + runtimeAddress
                + "/" + (acquiredImage != null));
    }

    /**
     * Simulates a Java-side rendered-present invocation failure for translation tests.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param int sourceLayoutValue Layout the external renderer left the image in
     * @param MemorySegment submitResult Writable submit result
     * @return int Never returns; always throws
     */
    private static int throwingRenderedPresent(long runtimeAddress, int sourceLayoutValue,
                                               MemorySegment submitResult) {
        throw new IllegalStateException("Injected rendered-present failure at " + runtimeAddress
                + "/" + sourceLayoutValue + "/" + (submitResult != null));
    }

    /**
     * Writes a deterministic acquired-image record through Java-only storage.
     *     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param MemorySegment acquiredImage Writable acquired-image record
     * @return int Success operation result
     */
    private static int acquiredImageSuccessfully(long runtimeAddress,
                                                 MemorySegment acquiredImage) {
        acquiredImage.set(ValueLayout.JAVA_LONG, 0, 0x6002L);
        acquiredImage.set(ValueLayout.JAVA_INT, 8, 2);
        acquiredImage.set(ValueLayout.JAVA_INT, 12, 1280);
        acquiredImage.set(ValueLayout.JAVA_INT, 16, 720);
        acquiredImage.set(ValueLayout.JAVA_INT, 20, 2);
        acquiredImage.set(ValueLayout.JAVA_INT, 24, 0);
        return runtimeAddress == 0L ? 0 : 1;
    }

    /**
     * Writes a deterministic rendered-present result through Java-only storage.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param int sourceLayoutValue Layout the external renderer left the image in
     * @param MemorySegment submitResult Writable submit result
     * @return int Success operation result
     */
    private static int submitAndPresentRenderedFrameSuccessfully(
            long runtimeAddress, int sourceLayoutValue, MemorySegment submitResult) {
        submitResult.fill((byte) 0);
        submitResult.set(ValueLayout.JAVA_INT, 4, -1003);
        return runtimeAddress == 0L && sourceLayoutValue == 2 ? 0 : 1;
    }

    /**
     * Writes deterministic combined clear-frame outputs through Java-only segments.
     *
     * @param long runtimeAddress Synthetic runtime value that is never dereferenced
     * @param int framebufferWidth Test framebuffer width
     * @param int framebufferHeight Test framebuffer height
     * @param float clearRed Test red clear channel
     * @param float clearGreen Test green clear channel
     * @param float clearBlue Test blue clear channel
     * @param MemorySegment beginResult Writable begin-frame output
     * @param MemorySegment priorMetrics Writable prior-metrics output
     * @param MemorySegment submitResult Writable submit-frame output
     * @return int Success operation result
     * @warning MemoryOwnership: The test runtime owns all segments; this method writes them
     *          synchronously and retains nothing.
     */
    private static int presentClearFrameSuccessfully(
            long runtimeAddress, int framebufferWidth, int framebufferHeight, float clearRed,
            float clearGreen, float clearBlue, MemorySegment beginResult,
            MemorySegment priorMetrics, MemorySegment submitResult) {
        beginResult.fill((byte) 0);
        priorMetrics.fill((byte) 0);
        submitResult.fill((byte) 0);
        beginResult.set(ValueLayout.JAVA_INT, 0, 1);
        submitResult.set(ValueLayout.JAVA_INT, 0, 3);
        return runtimeAddress == 0L && framebufferWidth == 1280 && framebufferHeight == 720
                && clearRed == 0.1f && clearGreen == 0.2f && clearBlue == 0.3f ? 0 : 1;
    }

    /**
     * @note ThreadSafety: Test-confined; one test thread owns each instance.
     * Observes Java-only frame invocations without retaining MemorySegments.
     * @warning MemoryOwnership: Stores only scalar addresses. The test runtime owns every
     *          observed MemorySegment and closes their confined Arena.
     */
    private static final class FrameInvocationObserver {
        private long m_first_begin_result_address;
        private long m_second_begin_result_address;
        private long m_first_prior_metrics_address;
        private long m_second_prior_metrics_address;
        private long m_first_submit_result_address;
        private long m_second_submit_result_address;
        private int m_begin_invocation_count;
        private int m_submit_and_present_clear_frame_invocation_count;
        private int m_begin_operation_result;
        private int m_submit_and_present_clear_frame_operation_result;
        private boolean m_should_alternate_metrics_validity;

        /**
         * @note ThreadSafety: Test-confined; invoke serially from the owning test thread.
         * Writes and observes one begin-frame result.
         *
         * @param long runtimeAddress Synthetic runtime value that is never dereferenced
         * @param int framebufferWidth Test framebuffer width
         * @param int framebufferHeight Test framebuffer height
         * @param MemorySegment beginResult Writable reusable begin-frame output
         * @param MemorySegment priorMetrics Writable reusable prior-metrics output
         * @return int Configured operation result
         * @warning MemoryOwnership: The test runtime owns both segments; this method records
         *          their scalar addresses, writes synchronously and retains no segment.
         */
        private int beginFrame(long runtimeAddress, int framebufferWidth, int framebufferHeight,
                               MemorySegment beginResult, MemorySegment priorMetrics) {
            beginResult.fill((byte) 0);
            priorMetrics.fill((byte) 0);
            if (m_begin_invocation_count == 0) {
                m_first_begin_result_address = beginResult.address();
                m_first_prior_metrics_address = priorMetrics.address();
            } else if (m_begin_invocation_count == 1) {
                m_second_begin_result_address = beginResult.address();
                m_second_prior_metrics_address = priorMetrics.address();
            }
            if (m_should_alternate_metrics_validity && m_begin_invocation_count == 0) {
                beginResult.set(ValueLayout.JAVA_INT, 12, 1);
                priorMetrics.set(ValueLayout.JAVA_LONG, 0, 91L);
            }
            beginResult.set(ValueLayout.JAVA_INT, 32, -1001);
            beginResult.set(ValueLayout.JAVA_INT, 36, -2001);
            ++m_begin_invocation_count;
            return runtimeAddress == 0L && framebufferWidth == 1280 && framebufferHeight == 720
                    ? m_begin_operation_result : 1;
        }

        /**
         * @note ThreadSafety: Test-confined; invoke serially from the owning test thread.
         * Writes and observes one clear-submit-and-present result.
         *
         * @param long runtimeAddress Synthetic runtime value that is never dereferenced
         * @param float clearRed Test red clear channel
         * @param float clearGreen Test green clear channel
         * @param float clearBlue Test blue clear channel
         * @param MemorySegment submitResult Writable reusable submit output
         * @return int Configured operation result
         * @warning MemoryOwnership: The test runtime owns submitResult; this method records its
         *          scalar address, writes synchronously and retains no segment.
         */
        private int submitAndPresentClearFrame(long runtimeAddress, float clearRed,
                                               float clearGreen, float clearBlue,
                                               MemorySegment submitResult) {
            submitResult.fill((byte) 0);
            if (m_submit_and_present_clear_frame_invocation_count == 0) {
                m_first_submit_result_address = submitResult.address();
            } else if (m_submit_and_present_clear_frame_invocation_count == 1) {
                m_second_submit_result_address = submitResult.address();
            }
            submitResult.set(ValueLayout.JAVA_INT, 4, -1002);
            ++m_submit_and_present_clear_frame_invocation_count;
            return runtimeAddress == 0L && clearRed == 0.1f && clearGreen == 0.2f
                    && clearBlue == 0.3f
                    ? m_submit_and_present_clear_frame_operation_result : 1;
        }
    }
}
