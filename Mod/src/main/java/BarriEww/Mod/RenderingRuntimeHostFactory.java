package BarriEww.Mod;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Interoperability.RenderingRuntimeRequestWriter;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * @note ThreadSafety: Render-thread-confined; every call happens on Minecraft's render thread.
 * Builds and tears down the rendering runtime host of one surface. Keeping this out of the mixin
 * means the decision logic is unit-testable and the mixin only forwards events.
 */
public final class RenderingRuntimeHostFactory {
    /** Bounded drain budget the host closes with. */
    public static final long m_drain_timeout_nanoseconds = 1_000_000_000L;

    private RenderingRuntimeHostFactory() {
    }

    /**
     * @note ThreadSafety: Render thread, during surface construction.
     * Creates the production transport, opens it and registers the host. Any failure is logged and
     * yields null so the surface keeps vanilla rendering.
     *
     * @param Path nativeLibraryPath Extracted FFM library
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed Minecraft handles
     * @param Logger logger Slow-path failure logger
     * @return RenderingRuntimeHost Opened host, or null when this surface stays vanilla
     */
    public static RenderingRuntimeHost createAndOpen(Path nativeLibraryPath,
                                                     PresentationBootstrapHandles bootstrapHandles,
                                                     Logger logger) {
        Objects.requireNonNull(nativeLibraryPath, "nativeLibraryPath");
        return createAndOpen(bootstrapHandles, logger,
            () -> new NativeRenderingRuntimeTransport(nativeLibraryPath, bootstrapHandles,
                RenderingLimits.createDevelopmentDefaults(),
                RenderingRuntimeRequestWriter.m_first_device_generation,
                m_drain_timeout_nanoseconds));
    }

    /**
     * @note ThreadSafety: Render thread; test seam.
     * Same contract as the production overload with an injected transport supplier.
     *
     * @param PresentationBootstrapHandles bootstrapHandles Borrowed Minecraft handles
     * @param Logger logger Slow-path failure logger
     * @param Supplier<RenderingRuntimeTransport> transportSupplier Supplies one transport per call
     * @return RenderingRuntimeHost Opened and registered host, or null when opening failed
     */
    public static RenderingRuntimeHost createAndOpen(PresentationBootstrapHandles bootstrapHandles,
                                                     Logger logger,
                                                     Supplier<RenderingRuntimeTransport>
                                                         transportSupplier) {
        Objects.requireNonNull(bootstrapHandles, "bootstrapHandles");
        Objects.requireNonNull(logger, "logger");
        Objects.requireNonNull(transportSupplier, "transportSupplier");
        final RenderingRuntimeTransport transport;
        try {
            transport = transportSupplier.get();
        } catch (RuntimeException constructionFailure) {
            logger.error("Rendering runtime transport construction failed; vanilla rendering "
                + "continues", constructionFailure);
            return null;
        }
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, bootstrapHandles, logger,
            m_drain_timeout_nanoseconds);
        if (!host.open()) {
            return null;
        }
        RenderingRuntimeHostRegistry.register(host);
        return host;
    }

    /**
     * @note ThreadSafety: Render thread at surface or device teardown; idempotent.
     * Unregisters and closes the host, containing any failure in the log.
     *
     * @param RenderingRuntimeHost host Host to close, or null
     * @param Logger logger Slow-path failure logger
     * @return boolean Whether a host was closed by this call
     */
    public static boolean closeQuietly(RenderingRuntimeHost host, Logger logger) {
        if (host == null) {
            return false;
        }
        Objects.requireNonNull(logger, "logger");
        RenderingRuntimeHostRegistry.unregister(host);
        try {
            host.close();
            logger.info("Rendering runtime closed before Minecraft Vulkan teardown");
        } catch (RuntimeException closeFailure) {
            logger.error("Rendering runtime close failed; the native address is consumed",
                closeFailure);
        }
        return true;
    }
}
