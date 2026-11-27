package BarriEww.Mod.Mixin;

import BarriEww.Core.Interoperability.NativePresentationRuntimeException;
import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Mod.BarriEwwClientInitializer;
import BarriEww.Mod.CorePresentationRuntimeFactory;
import BarriEww.Mod.MinecraftClearTakeoverReadiness;
import BarriEww.Mod.MinecraftHostColorTexture;
import net.minecraft.client.Minecraft;
import BarriEww.Mod.MinecraftVulkanBootstrapHandles;
import BarriEww.Mod.PresentationGenerationInputs;
import BarriEww.Mod.PresentationTakeoverCoordinator;
import BarriEww.Mod.RenderingRuntimeHost;
import BarriEww.Mod.RenderingRuntimeHostFactory;
import BarriEww.Mod.SwapchainPresentationFrame;
import com.mojang.blaze3d.systems.CommandEncoderBackend;
import com.mojang.blaze3d.systems.GpuSurface;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vulkan.VulkanDevice;
import com.mojang.blaze3d.vulkan.VulkanGpuSurface;
import java.nio.file.Path;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * @note ThreadSafety: Minecraft constructs the surface on its serialized render initialization path.
 * Coordinates Native presentation generations exclusively through VulkanGpuSurface backend methods.
 * @warning MemoryOwnership: Minecraft retains device and surface ownership. The per-surface
 * coordinator exclusively owns only the Core presentation runtime generations it creates.
 */
@Mixin(VulkanGpuSurface.class)
public abstract class VulkanGpuSurfaceMixin {
    private static final Logger m_logger = LoggerFactory.getLogger("Barri-Eww");

    @Shadow(aliases = "device")
    @Final
    private VulkanDevice m_device;

    @Shadow(aliases = "surface")
    @Final
    private long m_surface;

    @Shadow(aliases = "swapchainSuboptimal")
    private boolean m_swapchain_suboptimal;

    @Unique
    private Logger barrieww$m_logger = m_logger;

    @Unique
    private PresentationTakeoverCoordinator barrieww$m_presentation_takeover_coordinator;

    @Unique
    private RenderingRuntimeHost barrieww$m_rendering_runtime_host;

    @Unique
    private long barrieww$m_execution_sequence;

    /**
     * @note ThreadSafety: Called once at constructor TAIL on Minecraft's render initialization thread.
     * Retains the non-destructive borrowed-device log and creates one coordinator only after Native
     * library extraction has published a path.
     *
     * @param VulkanDevice device Minecraft Vulkan device supplied to the surface
     * @param long windowHandle Borrowed GLFW window handle supplied to Minecraft
     * @param CallbackInfo callbackInformation Mixin callback metadata
     * @warning MemoryOwnership: The probe borrows all Minecraft Vulkan objects and owns none.
     */
    @Inject(
        method = "<init>(Lcom/mojang/blaze3d/vulkan/VulkanDevice;J)V",
        at = @At("TAIL"))
    private void barrieww$probeBorrowedBootstrapHandles(
        VulkanDevice device,
        long windowHandle,
        CallbackInfo callbackInformation) {
        Optional<PresentationBootstrapHandles> bootstrapHandles =
            MinecraftVulkanBootstrapHandles.extractBorrowedHandles(m_device, m_surface);
        if (bootstrapHandles.isPresent()) {
            m_logger.info(
                "Borrowed Minecraft Vulkan bootstrap VkDevice=0x{}",
                Long.toHexString(bootstrapHandles.orElseThrow().logicalDeviceHandle()));
        }

        Optional<Path> nativeLibraryPath = BarriEwwClientInitializer.nativeLibraryPath();
        if (nativeLibraryPath.isPresent()) {
            barrieww$m_presentation_takeover_coordinator = new PresentationTakeoverCoordinator(
                new CorePresentationRuntimeFactory(nativeLibraryPath.orElseThrow()),
                barrieww$m_logger);
            if (bootstrapHandles.isPresent()) {
                barrieww$m_rendering_runtime_host = RenderingRuntimeHostFactory.createAndOpen(
                    nativeLibraryPath.orElseThrow(), bootstrapHandles.orElseThrow(),
                    barrieww$m_logger);
            }
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined generation transition at backend configure HEAD.
     * Supplies complete or explicitly unready generation inputs, mirrors coordinator recreation
     * state, and cancels vanilla swapchain creation only after a primed Native generation exists or
     * terminal interception is required.
     *
     * @param GpuSurface.Configuration configuration Requested surface generation configuration
     * @param CallbackInfo callbackInformation Cancellable Mixin callback metadata
     * @warning MemoryOwnership: Bootstrap handles and host texture readiness are borrowed snapshots;
     * the coordinator owns any runtime generation created from them.
     */
    @Inject(
        method = "configure(Lcom/mojang/blaze3d/systems/GpuSurface$Configuration;)V",
        at = @At("HEAD"),
        cancellable = true)
    private void barrieww$configurePresentationTakeover(
        GpuSurface.Configuration configuration,
        CallbackInfo callbackInformation) {
        PresentationTakeoverCoordinator coordinator =
            barrieww$m_presentation_takeover_coordinator;
        if (coordinator == null) {
            return;
        }

        Optional<PresentationBootstrapHandles> bootstrapHandles =
            MinecraftVulkanBootstrapHandles.extractBorrowedHandles(m_device, m_surface);
        boolean isHostColorTextureReady =
            MinecraftClearTakeoverReadiness.isMinecraftColorTextureReady();
        PresentationGenerationInputs generationInputs = new PresentationGenerationInputs(
            bootstrapHandles.orElse(null),
            configuration.width(),
            configuration.height(),
            true,
            isHostColorTextureReady);
        boolean shouldCancelVanillaConfigure = coordinator.configure(generationInputs);
        m_swapchain_suboptimal = coordinator.requiresReconfiguration();
        if (shouldCancelVanillaConfigure) {
            callbackInformation.cancel();
        }
    }

    /**
     * @note ThreadSafety: Render-thread-confined frame acquisition hot path.
     * Begins the Native frame and always suppresses vanilla acquisition while the current generation
     * is taken over, allowing the outer GpuSurface to publish its acquired state naturally.
     *
     * @param CallbackInfo callbackInformation Cancellable Mixin callback metadata
     * @warning MemoryOwnership: Uses coordinator-owned runtime state without transferring ownership.
     */
    @Inject(method = "acquireNextTexture()V", at = @At("HEAD"), cancellable = true)
    private void barrieww$acquirePresentationTexture(CallbackInfo callbackInformation) {
        PresentationTakeoverCoordinator coordinator =
            barrieww$m_presentation_takeover_coordinator;
        if (coordinator == null || !coordinator.isTakenOver()) {
            return;
        }

        coordinator.beginFrame();
        m_swapchain_suboptimal = coordinator.requiresReconfiguration();
        callbackInformation.cancel();
    }

    /**
     * @note ThreadSafety: Render-thread-confined backend frame hot path.
     * Converts only the Vulkan backend blit into an empty operation during takeover so the outer
     * GpuSurface publishes its blitted state naturally.
     *
     * @param CommandEncoderBackend commandEncoderBackend Unused Minecraft backend encoder
     * @param GpuTextureView sourceTextureView Borrowed Minecraft source color view
     * @param CallbackInfo callbackInformation Cancellable Mixin callback metadata
     * @warning MemoryOwnership: The encoder and texture view remain Minecraft-owned and are not used.
     */
    @Inject(
        method = "blitFromTexture(Lcom/mojang/blaze3d/systems/CommandEncoderBackend;"
            + "Lcom/mojang/blaze3d/textures/GpuTextureView;)V",
        at = @At("HEAD"),
        cancellable = true)
    private void barrieww$skipVanillaBlit(
        CommandEncoderBackend commandEncoderBackend,
        GpuTextureView sourceTextureView,
        CallbackInfo callbackInformation) {
        PresentationTakeoverCoordinator coordinator =
            barrieww$m_presentation_takeover_coordinator;
        if (coordinator == null || !coordinator.isTakenOver()) {
            return;
        }

        /* The presentation runtime acquired the swapchain image for this frame, so the engine can
           write that image directly and the blit has nothing left to do. */
        RenderingRuntimeHost renderingRuntimeHost = barrieww$m_rendering_runtime_host;
        if (renderingRuntimeHost != null && renderingRuntimeHost.isOpen()) {
            BarriEww.Core.Interoperability.PresentationAcquiredImage acquiredImage =
                coordinator.acquiredFrameImage();
            /* Minecraft finished its main target for this frame, so this is the moment where its
               declared attachment layout is true and the frame can be copied to the surface. */
            Minecraft minecraft = Minecraft.getInstance();
            BarriEww.Mod.MinecraftHostColorTexture sourceTexture =
                SwapchainPresentationFrame.captureSourceTexture(
                    minecraft == null ? null : minecraft.gameRenderer);
            if (SwapchainPresentationFrame.render(renderingRuntimeHost, acquiredImage,
                    sourceTexture, barrieww$next_execution_sequence())) {
                coordinator.markFrameRendered();
            }
        }
        callbackInformation.cancel();
    }

    /**
     * @note ThreadSafety: Render-thread-confined frame presentation hot path.
     * Submits and presents the Native fixed-color frame and always suppresses vanilla presentation
     * while takeover remains active, allowing the outer GpuSurface to clear acquisition naturally.
     *
     * @param CallbackInfo callbackInformation Cancellable Mixin callback metadata
     * @warning MemoryOwnership: Uses coordinator-owned runtime state without transferring ownership.
     */
    @Inject(method = "present()V", at = @At("HEAD"), cancellable = true)
    private void barrieww$presentTakeoverFrame(CallbackInfo callbackInformation) {
        PresentationTakeoverCoordinator coordinator =
            barrieww$m_presentation_takeover_coordinator;
        if (coordinator == null || !coordinator.isTakenOver()) {
            return;
        }

        if (coordinator.hasRenderedFrame()) {
            coordinator.presentRenderedFrame(SwapchainPresentationFrame.presentedSourceLayout());
        } else {
            coordinator.presentFrame();
        }
        m_swapchain_suboptimal = coordinator.requiresReconfiguration();
        callbackInformation.cancel();
    }

    /**
     * @return long Monotonic execution sequence of this surface's presentation frames
     */
    @Unique
    private long barrieww$next_execution_sequence() {
        return ++barrieww$m_execution_sequence;
    }

    /**
     * @note ThreadSafety: Render-thread-confined teardown at backend close HEAD.
     * Closes the coordinator before Minecraft destroys surface-related objects and contains one
     * checked Core close failure without retrying the consumed Native runtime address.
     *
     * @param CallbackInfo callbackInformation Non-cancellable Mixin callback metadata
     * @warning MemoryOwnership: The sole destroy attempt finalizes the Native address. This callback
     * detaches the coordinator first and allows Minecraft to continue teardown after checked failure.
     */
    @Inject(method = "close()V", at = @At("HEAD"))
    private void barrieww$closePresentationTakeover(CallbackInfo callbackInformation) {
        RenderingRuntimeHost renderingRuntimeHost = barrieww$m_rendering_runtime_host;
        barrieww$m_rendering_runtime_host = null;
        RenderingRuntimeHostFactory.closeQuietly(renderingRuntimeHost, barrieww$m_logger);
        PresentationTakeoverCoordinator coordinator =
            barrieww$m_presentation_takeover_coordinator;
        if (coordinator == null) {
            return;
        }
        barrieww$m_presentation_takeover_coordinator = null;

        try {
            coordinator.close();
            barrieww$m_logger.info(
                "Presentation takeover closed before Minecraft Vulkan surface teardown");
        } catch (NativePresentationRuntimeException closeFailure) {
            barrieww$m_logger.error(
                "Presentation takeover close failed; Native symbol='"
                    + closeFailure.nativeSymbolName()
                    + "', operation result=" + closeFailure.operationResultCode()
                    + ", Vulkan result=" + closeFailure.vulkanResult(),
                closeFailure);
        }
    }
}
