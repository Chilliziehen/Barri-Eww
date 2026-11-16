package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Foundation.CheckedArithmetic;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Foundation.ResourceRangeKind;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete specification of one image resource.
 */
public final class ImageResourceDescription implements ResourceDescription {
    private static final Set<ResourceUsage> m_buffer_only_usage = Set.of(ResourceUsage.VERTEX,
            ResourceUsage.INDEX, ResourceUsage.INDIRECT, ResourceUsage.UNIFORM);

    private final ResourceOwnership m_ownership;
    private final ImageDimension m_dimension;
    private final CommandStreamImageFormat m_format;
    private final int m_width;
    private final int m_height;
    private final int m_depth;
    private final int m_mipmap_level_count;
    private final int m_array_layer_count;
    private final int m_sample_count;
    private final Set<ResourceUsage> m_usage;

    /**
     * @param ResourceOwnership ownership Logical retention policy
     * @param ImageDimension dimension Declared dimensionality
     * @param CommandStreamImageFormat format Neutral image format
     * @param int width Width in texels; positive
     * @param int height Height in texels; positive
     * @param int depth Depth in texels; positive
     * @param int mipmapLevelCount Mip level count; positive
     * @param int arrayLayerCount Array layer count; positive
     * @param int sampleCount Capability-neutral sample count; one of 1, 2, 4, 8
     * @param Set<ResourceUsage> usage Non-empty usage set without buffer-only usage
     * @throws IllegalArgumentException When a field is outside its domain
     */
    public ImageResourceDescription(ResourceOwnership ownership, ImageDimension dimension,
                                    CommandStreamImageFormat format, int width, int height,
                                    int depth, int mipmapLevelCount, int arrayLayerCount,
                                    int sampleCount, Set<ResourceUsage> usage) {
        if (width <= 0 || height <= 0 || depth <= 0) {
            throw new IllegalArgumentException("Image extent must be positive: " + width + "x"
                    + height + "x" + depth);
        }
        if (mipmapLevelCount <= 0 || arrayLayerCount <= 0) {
            throw new IllegalArgumentException("Mip and layer counts must be positive");
        }
        if (sampleCount != 1 && sampleCount != 2 && sampleCount != 4 && sampleCount != 8) {
            throw new IllegalArgumentException("Unsupported sample count: " + sampleCount);
        }
        if (dimension == ImageDimension.ONE_DIMENSIONAL && (height != 1 || depth != 1)) {
            throw new IllegalArgumentException("One-dimensional images need height = depth = 1");
        }
        if (dimension == ImageDimension.TWO_DIMENSIONAL && depth != 1) {
            throw new IllegalArgumentException("Two-dimensional images need depth = 1");
        }
        if (dimension == ImageDimension.THREE_DIMENSIONAL && arrayLayerCount != 1) {
            throw new IllegalArgumentException("Three-dimensional images need one array layer");
        }
        Set<ResourceUsage> copiedUsage = Set.copyOf(Objects.requireNonNull(usage, "usage"));
        if (copiedUsage.isEmpty()) {
            throw new IllegalArgumentException("Image usage must not be empty");
        }
        for (ResourceUsage resourceUsage : copiedUsage) {
            if (m_buffer_only_usage.contains(resourceUsage)) {
                throw new IllegalArgumentException("Image cannot declare buffer-only usage "
                        + resourceUsage);
            }
        }
        m_ownership = Objects.requireNonNull(ownership, "ownership");
        m_dimension = Objects.requireNonNull(dimension, "dimension");
        m_format = Objects.requireNonNull(format, "format");
        m_width = width;
        m_height = height;
        m_depth = depth;
        m_mipmap_level_count = mipmapLevelCount;
        m_array_layer_count = arrayLayerCount;
        m_sample_count = sampleCount;
        m_usage = copiedUsage;
    }

    /**
     * @return ResourceKind Always IMAGE
     */
    @Override
    public ResourceKind getResourceKind() {
        return ResourceKind.IMAGE;
    }

    /**
     * @return ResourceOwnership Logical retention policy
     */
    @Override
    public ResourceOwnership getOwnership() {
        return m_ownership;
    }

    /**
     * @return Set<ResourceUsage> Immutable declared usage
     */
    @Override
    public Set<ResourceUsage> getUsage() {
        return m_usage;
    }

    /**
     * @return ImageDimension Declared dimensionality
     */
    public ImageDimension getDimension() {
        return m_dimension;
    }

    /**
     * @return CommandStreamImageFormat Neutral image format
     */
    public CommandStreamImageFormat getFormat() {
        return m_format;
    }

    /**
     * @return int Width in texels
     */
    public int getWidth() {
        return m_width;
    }

    /**
     * @return int Height in texels
     */
    public int getHeight() {
        return m_height;
    }

    /**
     * @return int Depth in texels
     */
    public int getDepth() {
        return m_depth;
    }

    /**
     * @return int Mip level count
     */
    public int getMipmapLevelCount() {
        return m_mipmap_level_count;
    }

    /**
     * @return int Array layer count
     */
    public int getArrayLayerCount() {
        return m_array_layer_count;
    }

    /**
     * @return int Capability-neutral sample count
     */
    public int getSampleCount() {
        return m_sample_count;
    }

    /**
     * @param ResourceRange resourceRange Range that must fit this image
     * @throws IllegalArgumentException When the range is not an image subresource range, mixes an
     *         aspect the format does not have, or exceeds the mip and layer extents
     */
    @Override
    public void validateRange(ResourceRange resourceRange) {
        Objects.requireNonNull(resourceRange, "resourceRange");
        if (resourceRange.getRangeKind() != ResourceRangeKind.IMAGE_SUBRESOURCE) {
            throw new IllegalArgumentException("Image description requires an image range but got "
                    + resourceRange.getRangeKind());
        }
        requireCompatibleAspects(resourceRange.getAspectMask());
        int mipEnd = m_mipmap_level_count;
        int layerEnd = m_array_layer_count;
        CheckedArithmetic.addByteCounts(resourceRange.getBaseMipLevel(),
                resourceRange.getMipLevelCount());
        CheckedArithmetic.addByteCounts(resourceRange.getBaseArrayLayer(),
                resourceRange.getArrayLayerCount());
        if (resourceRange.getBaseMipLevel() + resourceRange.getMipLevelCount() > mipEnd) {
            throw new IllegalArgumentException("Mip range exceeds the image description");
        }
        if (resourceRange.getBaseArrayLayer() + resourceRange.getArrayLayerCount() > layerEnd) {
            throw new IllegalArgumentException("Array layer range exceeds the image description");
        }
    }

    /**
     * @return ResourceRange Range covering every aspect, mip level and array layer
     */
    @Override
    public ResourceRange getWholeRange() {
        int aspectMask = switch (m_format) {
            case D32_FLOAT -> ImageAspect.DEPTH.getAspectMask();
            case D24_UNORM_S8_UINT -> ImageAspect.DEPTH.getAspectMask()
                    | ImageAspect.STENCIL.getAspectMask();
            default -> ImageAspect.COLOR.getAspectMask();
        };
        return ResourceRange.createImageRange(aspectMask, 0, m_mipmap_level_count, 0,
                m_array_layer_count);
    }

    private void requireCompatibleAspects(int aspectMask) {
        int colorMask = ImageAspect.COLOR.getAspectMask();
        int depthMask = ImageAspect.DEPTH.getAspectMask();
        int stencilMask = ImageAspect.STENCIL.getAspectMask();
        switch (m_format) {
            case D32_FLOAT -> {
                if ((aspectMask & ~depthMask) != 0) {
                    throw new IllegalArgumentException("D32_FLOAT supports only the depth aspect");
                }
            }
            case D24_UNORM_S8_UINT -> {
                if ((aspectMask & colorMask) != 0) {
                    throw new IllegalArgumentException(
                            "D24_UNORM_S8_UINT supports depth and stencil aspects only");
                }
                if ((aspectMask & (depthMask | stencilMask)) == 0) {
                    throw new IllegalArgumentException("Depth-stencil range needs an aspect");
                }
            }
            default -> {
                if ((aspectMask & ~colorMask) != 0) {
                    throw new IllegalArgumentException("Color format supports only the color aspect");
                }
            }
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ImageResourceDescription otherDescription)) {
            return false;
        }
        return m_ownership == otherDescription.m_ownership
                && m_dimension == otherDescription.m_dimension
                && m_format == otherDescription.m_format
                && m_width == otherDescription.m_width && m_height == otherDescription.m_height
                && m_depth == otherDescription.m_depth
                && m_mipmap_level_count == otherDescription.m_mipmap_level_count
                && m_array_layer_count == otherDescription.m_array_layer_count
                && m_sample_count == otherDescription.m_sample_count
                && m_usage.equals(otherDescription.m_usage);
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_ownership, m_dimension, m_format, m_width, m_height, m_depth,
                m_mipmap_level_count, m_array_layer_count, m_sample_count, m_usage);
    }

    @Override
    public String toString() {
        return "ImageResourceDescription[" + m_dimension + " " + m_format + " " + m_width + "x"
                + m_height + "x" + m_depth + ", mips=" + m_mipmap_level_count + ", layers="
                + m_array_layer_count + ", samples=" + m_sample_count + ", ownership="
                + m_ownership + ", usage=" + m_usage + "]";
    }
}
