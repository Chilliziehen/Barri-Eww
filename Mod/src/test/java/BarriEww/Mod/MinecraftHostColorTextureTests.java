package BarriEww.Mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import BarriEww.Core.Interoperability.PresentationBootstrapHandles;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vulkan.VulkanGpuTexture;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.GameRenderer;
import org.junit.jupiter.api.Test;
import org.lwjgl.vulkan.VK10;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @note ThreadSafety: Each test owns its mocks, fake transport and host; no shared state.
 * Covers the host-texture capture rules and the import call the host makes with them.
 */
final class MinecraftHostColorTextureTests {
    private static final Logger m_logger = LoggerFactory.getLogger("Barri-Eww-Test");
    private static final PresentationBootstrapHandles m_handles =
        new PresentationBootstrapHandles(11L, 22L, 33L, 44L, 55L, 55L, 0, 0);

    private static VulkanGpuTexture createVulkanTexture(GpuFormat format, int width, int height,
                                                        long vkImageHandle) {
        VulkanGpuTexture texture = mock(VulkanGpuTexture.class);
        when(texture.getFormat()).thenReturn(format);
        when(texture.getWidth(0)).thenReturn(width);
        when(texture.getHeight(0)).thenReturn(height);
        when(texture.getDepthOrLayers()).thenReturn(1);
        when(texture.getMipLevels()).thenReturn(1);
        when(texture.usage()).thenReturn(
            GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING);
        when(texture.isClosed()).thenReturn(false);
        when(texture.vkImage()).thenReturn(vkImageHandle);
        return texture;
    }

    private static GpuTextureView createView(GpuTexture texture, int width, int height) {
        GpuTextureView view = mock(GpuTextureView.class);
        when(view.texture()).thenReturn(texture);
        when(view.getWidth(0)).thenReturn(width);
        when(view.getHeight(0)).thenReturn(height);
        when(view.baseMipLevel()).thenReturn(0);
        when(view.mipLevels()).thenReturn(1);
        when(view.isClosed()).thenReturn(false);
        return view;
    }

    @Test
    void captureAcceptsAReadyRgbaColorTexture() {
        VulkanGpuTexture texture = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0x1234L);
        GpuTextureView view = createView(texture, 16, 16);

        Optional<MinecraftHostColorTexture> capture = MinecraftHostColorTexture.tryCapture(texture,
            view, VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);

        assertTrue(capture.isPresent());
        MinecraftHostColorTexture hostTexture = capture.orElseThrow();
        assertEquals(0x1234L, hostTexture.vkImageHandle());
        assertEquals(MinecraftHostColorTexture.m_neutral_format_rgba8_unorm,
            hostTexture.neutralFormatCode());
        assertEquals(16, hostTexture.width());
        assertEquals(16, hostTexture.height());
        assertEquals(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL, hostTexture.declaredLayout());
    }

    @Test
    void captureMapsOnlyTheTwoSupportedFormats() {
        assertEquals(MinecraftHostColorTexture.m_neutral_format_rgba8_unorm,
            MinecraftHostColorTexture.neutralFormatCodeOf(GpuFormat.RGBA8_UNORM));
        assertEquals(MinecraftHostColorTexture.m_neutral_format_rgba16_float,
            MinecraftHostColorTexture.neutralFormatCodeOf(GpuFormat.RGBA16_FLOAT));
        assertEquals(0, MinecraftHostColorTexture.neutralFormatCodeOf(GpuFormat.RGBA8_SNORM));
        assertEquals(0, MinecraftHostColorTexture.neutralFormatCodeOf(GpuFormat.RGB8_UNORM));

        VulkanGpuTexture unsupported = createVulkanTexture(GpuFormat.RGBA8_SNORM, 16, 16, 0x1234L);
        assertTrue(MinecraftHostColorTexture.tryCapture(unsupported, createView(unsupported, 16, 16),
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
    }

    @Test
    void captureRejectsUnacceptedLayoutsAndUnreadyTextures() {
        VulkanGpuTexture texture = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0x1234L);
        GpuTextureView view = createView(texture, 16, 16);

        assertTrue(MinecraftHostColorTexture.tryCapture(texture, view,
            VK10.VK_IMAGE_LAYOUT_UNDEFINED).isEmpty());
        assertFalse(MinecraftHostColorTexture.isAcceptedLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED));
        assertTrue(MinecraftHostColorTexture.isAcceptedLayout(
            VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL));

        when(texture.isClosed()).thenReturn(true);
        assertTrue(MinecraftHostColorTexture.tryCapture(texture, view,
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
    }

    @Test
    void captureRejectsNonVulkanTexturesAndNullHandles() {
        GpuTexture foreignTexture = mock(GpuTexture.class);
        when(foreignTexture.getFormat()).thenReturn(GpuFormat.RGBA8_UNORM);
        when(foreignTexture.getWidth(0)).thenReturn(16);
        when(foreignTexture.getHeight(0)).thenReturn(16);
        when(foreignTexture.getDepthOrLayers()).thenReturn(1);
        when(foreignTexture.getMipLevels()).thenReturn(1);
        when(foreignTexture.usage()).thenReturn(
            GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING);
        when(foreignTexture.isClosed()).thenReturn(false);
        GpuTextureView foreignView = createView(foreignTexture, 16, 16);
        assertTrue(MinecraftHostColorTexture.tryCapture(foreignTexture, foreignView,
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());

        VulkanGpuTexture nullHandle = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0L);
        assertTrue(MinecraftHostColorTexture.tryCapture(nullHandle, createView(nullHandle, 16, 16),
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
    }

    /** Transport that records the import calls it receives. */
    private static final class ImportRecordingTransport implements RenderingRuntimeTransport {
        private final List<String> m_calls = new ArrayList<>();
        private boolean m_import_fails;
        private BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
            m_device_capabilities;

        @Override
        public long createRuntime() {
            m_calls.add("create");
            return 77L;
        }

        @Override
        public void attachDevice(long runtimeToken) {
            m_calls.add("attach:" + runtimeToken);
        }

        @Override
        public BarriEww.Core.Rendering.Interoperability.RenderingFrameTransport createFrameTransport(
                long runtimeToken) {
            throw new IllegalStateException("this fake does not execute frames");
        }

        @Override
        public BarriEww.Core.Rendering.Interoperability.RenderingDeviceCapabilities
                getDeviceCapabilities() {
            return m_device_capabilities;
        }

        @Override
        public void importExternalImage(long runtimeToken, long registrationToken, long imageHandle,
                                        int neutralFormat, int width, int height,
                                        int initialLayout) throws RenderingOperationException {
            m_calls.add("import:" + registrationToken + ":" + imageHandle + ":" + neutralFormat + ":"
                + width + "x" + height + ":" + initialLayout);
            if (m_import_fails) {
                throw new RenderingOperationException(
                    new BarriEww.Core.Rendering.Foundation.RenderingFailure(
                        BarriEww.Core.Rendering.Foundation.RenderingErrorCode.INTERNAL_FAILURE,
                        null, 0L, null, "importExternalImage", "fake import failure", null));
            }
        }

        @Override
        public void drainRuntime(long runtimeToken, long timeoutNanoseconds) {
            m_calls.add("drain:" + runtimeToken);
        }

        @Override
        public void destroyRuntime(long runtimeToken) {
            m_calls.add("destroy:" + runtimeToken);
        }

        @Override
        public void close() {
            m_calls.add("close");
        }
    }

    @Test
    void hostImportsTheTextureOncePerIdentityAndExtent() {
        ImportRecordingTransport transport = new ImportRecordingTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        assertTrue(host.open());
        VulkanGpuTexture texture = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0x1234L);
        MinecraftHostColorTexture hostTexture = MinecraftHostColorTexture.tryCapture(texture,
            createView(texture, 16, 16), VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            .orElseThrow();

        long firstToken = host.importHostColorTexture(hostTexture);
        long repeatedToken = host.importHostColorTexture(hostTexture);

        assertEquals(RenderingRuntimeHost.m_first_registration_token, firstToken);
        assertEquals(firstToken, repeatedToken);
        assertEquals(firstToken, host.getImportedRegistrationToken());
        assertEquals(1L, transport.m_calls.stream().filter(call -> call.startsWith("import:"))
            .count());
        assertEquals("import:" + firstToken + ":4660:1:16x16:2", transport.m_calls.get(2));

        /* A different texture identity gets a new token. */
        VulkanGpuTexture resized = createVulkanTexture(GpuFormat.RGBA8_UNORM, 32, 32, 0x9999L);
        MinecraftHostColorTexture resizedTexture = MinecraftHostColorTexture.tryCapture(resized,
            createView(resized, 32, 32), VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            .orElseThrow();
        assertEquals(RenderingRuntimeHost.m_first_registration_token + 1L,
            host.importHostColorTexture(resizedTexture));
        host.close();
    }

    @Test
    void hostKeepsOneRegistrationPerRotatingSwapchainImage() {
        ImportRecordingTransport transport = new ImportRecordingTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        assertTrue(host.open());
        final long firstImageHandle = 0x6000L;
        final long secondImageHandle = 0x6001L;
        final long thirdImageHandle = 0x6002L;

        long firstToken = host.importHostImage(firstImageHandle, 2, 1280, 720, 0);
        long secondToken = host.importHostImage(secondImageHandle, 2, 1280, 720, 0);
        long thirdToken = host.importHostImage(thirdImageHandle, 2, 1280, 720, 0);
        /* A rotation returns to the first image, which keeps the token it already owns. */
        assertEquals(firstToken, host.importHostImage(firstImageHandle, 2, 1280, 720, 0));
        assertEquals(secondToken, host.importHostImage(secondImageHandle, 2, 1280, 720, 0));

        assertNotEquals(firstToken, secondToken);
        assertNotEquals(secondToken, thirdToken);
        assertEquals(3L, transport.m_calls.stream()
            .filter(call -> call.startsWith("import:")).count());
        assertEquals("import:" + thirdToken + ":24578:2:1280x720:0",
            transport.m_calls.get(4));

        /* A recreated image with a new extent gets a new token for the same handle. */
        long resizedToken = host.importHostImage(firstImageHandle, 2, 1920, 1080, 0);
        assertNotEquals(firstToken, resizedToken);
        assertEquals(resizedToken, host.getImportedRegistrationToken());

        assertEquals(0L, host.importHostImage(0L, 2, 1280, 720, 0));
        host.close();
        assertEquals(0L, host.importHostImage(firstImageHandle, 2, 1280, 720, 0));
    }

    @Test
    void hostSkipsImportWithoutAnOpenRuntimeAndContainsFailures() {        ImportRecordingTransport transport = new ImportRecordingTransport();
        RenderingRuntimeHost host = new RenderingRuntimeHost(transport, m_handles, m_logger,
            1000000L);
        VulkanGpuTexture texture = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0x1234L);
        MinecraftHostColorTexture hostTexture = MinecraftHostColorTexture.tryCapture(texture,
            createView(texture, 16, 16), VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            .orElseThrow();

        assertEquals(0L, host.importHostColorTexture(hostTexture));
        assertEquals(0L, host.importHostColorTexture(null));

        assertTrue(host.open());
        transport.m_import_fails = true;
        assertEquals(0L, host.importHostColorTexture(hostTexture));
        assertFalse(host.isDisabled());
        assertEquals(0L, host.getImportedRegistrationToken());
        host.close();
    }

    @Test
    void rendererCaptureResolvesTheMainRenderTargetAndRejectsMissingOnes() {
        VulkanGpuTexture texture = createVulkanTexture(GpuFormat.RGBA8_UNORM, 16, 16, 0x1234L);
        GpuTextureView view = createView(texture, 16, 16);
        RenderTarget renderTarget = mock(RenderTarget.class);
        when(renderTarget.getColorTextureView()).thenReturn(view);
        GameRenderer gameRenderer = mock(GameRenderer.class);
        when(gameRenderer.mainRenderTarget()).thenReturn(renderTarget);

        Optional<MinecraftHostColorTexture> capture = MinecraftHostColorTexture.tryCapture(
            gameRenderer, VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        assertTrue(capture.isPresent());
        assertEquals(0x1234L, capture.orElseThrow().vkImageHandle());

        assertTrue(MinecraftHostColorTexture.tryCapture(null,
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
        GameRenderer withoutTarget = mock(GameRenderer.class);
        when(withoutTarget.mainRenderTarget()).thenReturn(null);
        assertTrue(MinecraftHostColorTexture.tryCapture(withoutTarget,
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
        RenderTarget emptyTarget = mock(RenderTarget.class);
        when(emptyTarget.getColorTextureView()).thenReturn(null);
        GameRenderer withoutView = mock(GameRenderer.class);
        when(withoutView.mainRenderTarget()).thenReturn(emptyTarget);
        assertTrue(MinecraftHostColorTexture.tryCapture(withoutView,
            VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).isEmpty());
    }
}
