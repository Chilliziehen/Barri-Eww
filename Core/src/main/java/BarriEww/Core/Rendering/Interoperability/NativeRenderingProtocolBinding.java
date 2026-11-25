package BarriEww.Core.Rendering.Interoperability;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * @note ThreadSafety: One binding belongs to one runtime owner thread; every call is synchronous.
 * Resolved FFM handles of the 0.2 rendering runtime exports. Request and response segments stay
 * owned by the caller; the binding keeps only the library arena and the resolved method handles, and
 * never passes a Java object across the boundary.
 */
public final class NativeRenderingProtocolBinding implements AutoCloseable {
    public static final String m_attach_device_symbol_name =
            "barriEwwAttachVulkanDeviceVersion1";
    public static final String m_import_image_symbol_name =
            "barriEwwImportExternalImageVersion1";
    public static final String m_create_symbol_name = "barriEwwCreateRenderingRuntimeVersion1";
    public static final String m_realize_symbol_name = "barriEwwRealizeRenderingFrameVersion1";
    public static final String m_enqueue_symbol_name = "barriEwwEnqueueRenderingFrameVersion1";
    public static final String m_poll_symbol_name = "barriEwwPollRenderingExecutionVersion1";
    public static final String m_submit_symbol_name =
            "barriEwwSubmitReadyRenderingExecutionVersion1";
    public static final String m_cancel_symbol_name = "barriEwwCancelRenderingExecutionVersion1";
    public static final String m_release_symbol_name = "barriEwwReleaseRenderingExecutionVersion1";
    public static final String m_release_frame_symbol_name =
            "barriEwwReleaseRenderingFrameResourcesVersion1";
    public static final String m_drain_symbol_name = "barriEwwDrainRenderingRuntimeVersion1";
    public static final String m_destroy_symbol_name = "barriEwwDestroyRenderingRuntimeVersion1";

    private final Arena m_library_arena;
    private final MethodHandle m_attach_device_handle;
    private final MethodHandle m_import_image_handle;
    private final MethodHandle m_create_handle;
    private final MethodHandle m_realize_handle;
    private final MethodHandle m_enqueue_handle;
    private final MethodHandle m_poll_handle;
    private final MethodHandle m_submit_handle;
    private final MethodHandle m_cancel_handle;
    private final MethodHandle m_release_handle;
    private final MethodHandle m_release_frame_handle;
    private final MethodHandle m_drain_handle;
    private final MethodHandle m_destroy_handle;
    private boolean m_is_closed;

    private NativeRenderingProtocolBinding(Arena libraryArena, MethodHandle attachDeviceHandle,
                                           MethodHandle importImageHandle,
                                           MethodHandle createHandle,
                                           MethodHandle realizeHandle,
                                           MethodHandle enqueueHandle, MethodHandle pollHandle,
                                           MethodHandle submitHandle, MethodHandle cancelHandle,
                                           MethodHandle releaseHandle,
                                           MethodHandle releaseFrameHandle,
                                           MethodHandle drainHandle,
                                           MethodHandle destroyHandle) {
        m_library_arena = libraryArena;
        m_attach_device_handle = attachDeviceHandle;
        m_import_image_handle = importImageHandle;
        m_create_handle = createHandle;
        m_realize_handle = realizeHandle;
        m_enqueue_handle = enqueueHandle;
        m_poll_handle = pollHandle;
        m_submit_handle = submitHandle;
        m_cancel_handle = cancelHandle;
        m_release_handle = releaseHandle;
        m_release_frame_handle = releaseFrameHandle;
        m_drain_handle = drainHandle;
        m_destroy_handle = destroyHandle;
    }

    /**
     * @param Path nativeLibraryPath Absolute path of the FFM shared library
     * @return NativeRenderingProtocolBinding Resolved binding
     * @throws IOException When the library file is missing or a symbol cannot be resolved
     */
    public static NativeRenderingProtocolBinding open(Path nativeLibraryPath) throws IOException {
        Objects.requireNonNull(nativeLibraryPath, "nativeLibraryPath");
        if (!nativeLibraryPath.isAbsolute()) {
            throw new IOException("native library path must be absolute: " + nativeLibraryPath);
        }
        if (!Files.isRegularFile(nativeLibraryPath)) {
            throw new IOException("native library does not exist: " + nativeLibraryPath);
        }
        Arena libraryArena = Arena.ofShared();
        try {
            SymbolLookup library = SymbolLookup.libraryLookup(nativeLibraryPath, libraryArena);
            Linker linker = Linker.nativeLinker();
            FunctionDescriptor requestDescriptor = FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                    ValueLayout.ADDRESS, ValueLayout.JAVA_LONG);
            FunctionDescriptor tokenRequestDescriptor = FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS,
                    ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG);
            return new NativeRenderingProtocolBinding(libraryArena,
                    resolve(linker, library, m_attach_device_symbol_name,
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG,
                                    ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                                    ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT,
                                    ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_import_image_symbol_name,
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG,
                                    ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                                    ValueLayout.JAVA_INT, ValueLayout.JAVA_INT,
                                    ValueLayout.JAVA_INT, ValueLayout.JAVA_INT,
                                    ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_create_symbol_name, requestDescriptor),
                    resolve(linker, library, m_realize_symbol_name, tokenRequestDescriptor),
                    resolve(linker, library, m_enqueue_symbol_name, tokenRequestDescriptor),
                    resolve(linker, library, m_poll_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_submit_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_cancel_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_release_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_release_frame_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_drain_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)),
                    resolve(linker, library, m_destroy_symbol_name, FunctionDescriptor.of(
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS,
                            ValueLayout.JAVA_LONG)));
        } catch (RuntimeException openFailure) {
            libraryArena.close();
            throw new IOException("rendering runtime symbols are unavailable", openFailure);
        }
    }

    public int createRenderingRuntime(MemorySegment request, MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_create_handle, request, request.byteSize(), response,
                response.byteSize());
    }

    /**
     * @note ThreadSafety: Owner thread, right after create.
     * Attaches the host's Vulkan device to one runtime through the 0.2 boundary. The handles must
     * name real Vulkan objects that outlive the runtime.
     *
     * @param long runtimeToken Runtime token from create
     * @param long physicalDevice Borrowed VkPhysicalDevice handle
     * @param long logicalDevice Borrowed VkDevice handle
     * @param long graphicsQueue Borrowed VkQueue handle
     * @param int graphicsQueueFamily Family index of that queue
     * @param MemorySegment response Caller-owned response buffer
     * @return int Operation status
     * @throws RenderingInvocationException When the native call itself fails
     */
    public int attachVulkanDevice(long runtimeToken, long physicalDevice, long logicalDevice,
                                  long graphicsQueue, int graphicsQueueFamily,
                                  MemorySegment response) throws RenderingInvocationException {
        return invoke(m_attach_device_handle, runtimeToken, physicalDevice, logicalDevice,
                graphicsQueue, graphicsQueueFamily, response, response.byteSize());
    }

    /**
     * @note ThreadSafety: Owner thread, after attach and before the realize that uses the token.
     * Registers a host image so a BORROWED request resolves to it.
     *
     * @param long runtimeToken Runtime token
     * @param long registrationToken Token the borrowed request carries
     * @param long imageHandle Borrowed VkImage handle
     * @param int neutralFormat Neutral format code of that image
     * @param int width Image width in texels
     * @param int height Image height in texels
     * @param int initialLayout VkImageLayout the host left the image in
     * @param MemorySegment response Caller-owned response buffer
     * @return int Operation status
     * @throws RenderingInvocationException When the native call itself fails
     */
    public int importExternalImage(long runtimeToken, long registrationToken, long imageHandle,
                                   int neutralFormat, int width, int height, int initialLayout,
                                   MemorySegment response) throws RenderingInvocationException {
        return invoke(m_import_image_handle, runtimeToken, registrationToken, imageHandle,
                neutralFormat, width, height, initialLayout, response, response.byteSize());
    }

    public int realizeRenderingFrame(long runtimeToken, MemorySegment request,
                                     MemorySegment response) throws RenderingInvocationException {
        return invoke(m_realize_handle, runtimeToken, request, request.byteSize(), response,
                response.byteSize());
    }

    public int enqueueRenderingFrame(long runtimeToken, MemorySegment request,
                                     MemorySegment response) throws RenderingInvocationException {
        return invoke(m_enqueue_handle, runtimeToken, request, request.byteSize(), response,
                response.byteSize());
    }

    public int pollRenderingExecution(long runtimeToken, long ticketToken,
                                      long afterReceiptSequence, MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_poll_handle, runtimeToken, ticketToken, afterReceiptSequence, response,
                response.byteSize());
    }

    public int submitReadyRenderingExecution(long runtimeToken, long ticketToken,
                                             long presentationFrameToken, MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_submit_handle, runtimeToken, ticketToken, presentationFrameToken,
                response, response.byteSize());
    }

    public int cancelRenderingExecution(long runtimeToken, long ticketToken,
                                        MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_cancel_handle, runtimeToken, ticketToken, response,
                response.byteSize());
    }

    public int releaseRenderingExecution(long runtimeToken, long ticketToken,
                                         MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_release_handle, runtimeToken, ticketToken, response,
                response.byteSize());
    }

    public int releaseRenderingFrameResources(long runtimeToken, long frameTableToken,
                                              MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_release_frame_handle, runtimeToken, frameTableToken, response,
                response.byteSize());
    }

    public int drainRenderingRuntime(long runtimeToken, long timeoutNanoseconds,
                                     MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_drain_handle, runtimeToken, timeoutNanoseconds, response,
                response.byteSize());
    }

    public int destroyRenderingRuntime(long runtimeToken, MemorySegment response)
            throws RenderingInvocationException {
        return invoke(m_destroy_handle, runtimeToken, response, response.byteSize());
    }

    @Override
    public void close() {
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        m_library_arena.close();
    }

    private static MethodHandle resolve(Linker linker, SymbolLookup library, String symbolName,
                                        FunctionDescriptor descriptor) throws IOException {
        MemorySegment symbol = library.find(symbolName)
                .orElseThrow(() -> new IOException("Missing native symbol: " + symbolName));
        return linker.downcallHandle(symbol, descriptor);
    }

    private static int invoke(MethodHandle handle, Object... arguments)
            throws RenderingInvocationException {
        try {
            return (int) handle.invokeWithArguments(arguments);
        } catch (RuntimeException runtimeFailure) {
            throw new RenderingInvocationException("native call failed", runtimeFailure);
        } catch (Throwable invocationFailure) {
            throw new RenderingInvocationException("native call failed", invocationFailure);
        }
    }

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * Checked failure of one FFM invocation. It never represents a protocol status; those are
     * returned as integers and decoded from the response header.
     */
    public static final class RenderingInvocationException extends Exception {
        public RenderingInvocationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
