package BarriEww.Mod;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vulkan.VulkanGpuTexture;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.vulkan.VK10;

/**
 * @note ThreadSafety: Capture runs on Minecraft's render thread while its renderer state is stable;
 * the captured value is immutable afterwards.
 * Borrowed snapshot of Minecraft's main colour texture, ready to be imported as a BORROWED engine
 * resource. Minecraft exposes no image-layout query, so the caller declares the layout it knows the
 * texture is in; this class only accepts the layouts that make sense for reading its contents.
 * @warning MemoryOwnership: The texture and its VkImage stay owned by Minecraft; nothing here closes,
 * retains or reinterprets them.
 */
public final class MinecraftHostColorTexture {
    /** Neutral format code of an 8-bit RGBA colour texture. */
    public static final int m_neutral_format_rgba8_unorm = 1;
    /** Neutral format code of a 16-bit floating point RGBA colour texture. */
    public static final int m_neutral_format_rgba16_float = 3;

    private static final Set<Integer> m_accepted_layouts = Set.of(
        VK10.VK_IMAGE_LAYOUT_GENERAL,
        VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
        VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
        VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);

    private final long m_vk_image_handle;
    private final int m_neutral_format_code;
    private final int m_width;
    private final int m_height;
    private final int m_declared_layout;

    private MinecraftHostColorTexture(long vkImageHandle, int neutralFormatCode, int width,
                                      int height, int declaredLayout) {
        m_vk_image_handle = vkImageHandle;
        m_neutral_format_code = neutralFormatCode;
        m_width = width;
        m_height = height;
        m_declared_layout = declaredLayout;
    }

    /**
     * @note ThreadSafety: Render thread only, while the renderer's target state is stable.
     * Captures the renderer's live main colour texture with the caller-declared layout.
     *
     * @param GameRenderer gameRenderer Borrowed Minecraft game renderer, or null when absent
     * @param int declaredLayout VkImageLayout the caller knows the texture is in
     * @return Optional<MinecraftHostColorTexture> Capture, or empty when it is not importable
     */
    public static Optional<MinecraftHostColorTexture> tryCapture(GameRenderer gameRenderer,
                                                                 int declaredLayout) {
        try {
            if (gameRenderer == null) {
                return Optional.empty();
            }
            RenderTarget mainRenderTarget = gameRenderer.mainRenderTarget();
            if (mainRenderTarget == null) {
                return Optional.empty();
            }
            GpuTextureView colorTextureView = mainRenderTarget.getColorTextureView();
            if (colorTextureView == null) {
                return Optional.empty();
            }
            return tryCapture(colorTextureView.texture(), colorTextureView, declaredLayout);
        } catch (RuntimeException initializationFailure) {
            return Optional.empty();
        }
    }

    /**
     * @note ThreadSafety: Pure for texture state that stays immutable during the call.
     * Validates readiness, Vulkan identity, format mapping and the declared layout.
     *
     * @param GpuTexture texture Borrowed host colour texture
     * @param GpuTextureView textureView Borrowed full view of that texture
     * @param int declaredLayout VkImageLayout the caller knows the texture is in
     * @return Optional<MinecraftHostColorTexture> Capture, or empty when it is not importable
     */
    public static Optional<MinecraftHostColorTexture> tryCapture(GpuTexture texture,
                                                                 GpuTextureView textureView,
                                                                 int declaredLayout) {
        if (!m_accepted_layouts.contains(declaredLayout)) {
            return Optional.empty();
        }
        if (!MinecraftClearTakeoverReadiness.isReady(texture, textureView)) {
            return Optional.empty();
        }
        if (!(texture instanceof VulkanGpuTexture vulkanTexture)) {
            return Optional.empty();
        }
        final int neutralFormatCode = neutralFormatCodeOf(texture.getFormat());
        if (neutralFormatCode == 0) {
            return Optional.empty();
        }
        final long vkImageHandle = vulkanTexture.vkImage();
        if (vkImageHandle == 0L) {
            return Optional.empty();
        }
        return Optional.of(new MinecraftHostColorTexture(vkImageHandle, neutralFormatCode,
            textureView.getWidth(0), textureView.getHeight(0), declaredLayout));
    }

    /**
     * @param GpuFormat format Minecraft texture format
     * @return int Neutral format code this engine can bind, or zero when unsupported
     */
    public static int neutralFormatCodeOf(GpuFormat format) {
        if (format == GpuFormat.RGBA8_UNORM) {
            return m_neutral_format_rgba8_unorm;
        }
        if (format == GpuFormat.RGBA16_FLOAT) {
            return m_neutral_format_rgba16_float;
        }
        return 0;
    }

    /**
     * @param int declaredLayout Candidate layout
     * @return boolean Whether the layout is one this engine accepts for a read import
     */
    public static boolean isAcceptedLayout(int declaredLayout) {
        return m_accepted_layouts.contains(declaredLayout);
    }

    /**
     * @return long Borrowed VkImage handle
     */
    public long vkImageHandle() {
        return m_vk_image_handle;
    }

    /**
     * @return int Neutral format code of the texture
     */
    public int neutralFormatCode() {
        return m_neutral_format_code;
    }

    /**
     * @return int Texture width in texels
     */
    public int width() {
        return m_width;
    }

    /**
     * @return int Texture height in texels
     */
    public int height() {
        return m_height;
    }

    /**
     * @return int VkImageLayout the caller declared
     */
    public int declaredLayout() {
        return m_declared_layout;
    }
}
