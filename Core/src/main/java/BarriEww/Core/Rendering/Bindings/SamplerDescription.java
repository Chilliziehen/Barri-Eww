package BarriEww.Core.Rendering.Bindings;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete sampler state. Every field participates in the pipeline compatibility key; device
 * support is verified by the backend, never assumed here.
 */
public final class SamplerDescription {
    private final SamplerFilter m_minification_filter;
    private final SamplerFilter m_magnification_filter;
    private final SamplerFilter m_mipmap_filter;
    private final SamplerAddressMode m_horizontal_address;
    private final SamplerAddressMode m_vertical_address;
    private final SamplerAddressMode m_depth_address;
    private final float m_minimum_level_of_detail;
    private final float m_maximum_level_of_detail;
    private final float m_level_of_detail_bias;
    private final float m_maximum_anisotropy;
    private final boolean m_anisotropy_enabled;
    private final boolean m_comparison_enabled;
    private final CommandStreamCompareOperation m_comparison_operation;
    private final SamplerBorderColor m_border_color;

    /**
     * @param SamplerFilter minificationFilter Minification filter
     * @param SamplerFilter magnificationFilter Magnification filter
     * @param SamplerFilter mipmapFilter Mipmap filter
     * @param SamplerAddressMode horizontalAddress Horizontal address mode
     * @param SamplerAddressMode verticalAddress Vertical address mode
     * @param SamplerAddressMode depthAddress Depth address mode
     * @param float minimumLevelOfDetail Minimum level of detail; finite and not above the maximum
     * @param float maximumLevelOfDetail Maximum level of detail; finite
     * @param float levelOfDetailBias Level of detail bias; finite
     * @param float maximumAnisotropy Maximum anisotropy; finite and at least one
     * @param boolean anisotropyEnabled Whether anisotropic filtering is enabled
     * @param boolean comparisonEnabled Whether comparison sampling is enabled
     * @param CommandStreamCompareOperation comparisonOperation Comparison operation
     * @param SamplerBorderColor borderColor Border colour
     * @throws IllegalArgumentException When a level of detail is not finite or the range is inverted
     */
    public SamplerDescription(SamplerFilter minificationFilter, SamplerFilter magnificationFilter,
                              SamplerFilter mipmapFilter, SamplerAddressMode horizontalAddress,
                              SamplerAddressMode verticalAddress, SamplerAddressMode depthAddress,
                              float minimumLevelOfDetail, float maximumLevelOfDetail,
                              float levelOfDetailBias, float maximumAnisotropy,
                              boolean anisotropyEnabled, boolean comparisonEnabled,
                              CommandStreamCompareOperation comparisonOperation,
                              SamplerBorderColor borderColor) {
        if (!Float.isFinite(minimumLevelOfDetail) || !Float.isFinite(maximumLevelOfDetail)
                || !Float.isFinite(levelOfDetailBias) || !Float.isFinite(maximumAnisotropy)) {
            throw new IllegalArgumentException("Sampler numeric fields must be finite");
        }
        if (minimumLevelOfDetail > maximumLevelOfDetail) {
            throw new IllegalArgumentException(
                    "minimumLevelOfDetail must not exceed maximumLevelOfDetail");
        }
        if (maximumAnisotropy < 1.0f) {
            throw new IllegalArgumentException(
                    "maximumAnisotropy must be at least one: " + maximumAnisotropy);
        }
        m_minification_filter = Objects.requireNonNull(minificationFilter, "minificationFilter");
        m_magnification_filter = Objects.requireNonNull(magnificationFilter,
                "magnificationFilter");
        m_mipmap_filter = Objects.requireNonNull(mipmapFilter, "mipmapFilter");
        m_horizontal_address = Objects.requireNonNull(horizontalAddress, "horizontalAddress");
        m_vertical_address = Objects.requireNonNull(verticalAddress, "verticalAddress");
        m_depth_address = Objects.requireNonNull(depthAddress, "depthAddress");
        m_minimum_level_of_detail = minimumLevelOfDetail;
        m_maximum_level_of_detail = maximumLevelOfDetail;
        m_level_of_detail_bias = levelOfDetailBias;
        m_maximum_anisotropy = maximumAnisotropy;
        m_anisotropy_enabled = anisotropyEnabled;
        m_comparison_enabled = comparisonEnabled;
        m_comparison_operation = Objects.requireNonNull(comparisonOperation,
                "comparisonOperation");
        m_border_color = Objects.requireNonNull(borderColor, "borderColor");
    }

    /**
     * @return SamplerFilter Minification filter
     */
    public SamplerFilter getMinificationFilter() {
        return m_minification_filter;
    }

    /**
     * @return SamplerFilter Magnification filter
     */
    public SamplerFilter getMagnificationFilter() {
        return m_magnification_filter;
    }

    /**
     * @return SamplerFilter Mipmap filter
     */
    public SamplerFilter getMipmapFilter() {
        return m_mipmap_filter;
    }

    /**
     * @return SamplerAddressMode Horizontal address mode
     */
    public SamplerAddressMode getHorizontalAddress() {
        return m_horizontal_address;
    }

    /**
     * @return SamplerAddressMode Vertical address mode
     */
    public SamplerAddressMode getVerticalAddress() {
        return m_vertical_address;
    }

    /**
     * @return SamplerAddressMode Depth address mode
     */
    public SamplerAddressMode getDepthAddress() {
        return m_depth_address;
    }

    /**
     * @return float Minimum level of detail
     */
    public float getMinimumLevelOfDetail() {
        return m_minimum_level_of_detail;
    }

    /**
     * @return float Maximum level of detail
     */
    public float getMaximumLevelOfDetail() {
        return m_maximum_level_of_detail;
    }

    /**
     * @return float Level of detail bias
     */
    public float getLevelOfDetailBias() {
        return m_level_of_detail_bias;
    }

    /**
     * @return float Maximum anisotropy
     */
    public float getMaximumAnisotropy() {
        return m_maximum_anisotropy;
    }

    /**
     * @return boolean Whether anisotropic filtering is enabled
     */
    public boolean isAnisotropyEnabled() {
        return m_anisotropy_enabled;
    }

    /**
     * @return boolean Whether comparison sampling is enabled
     */
    public boolean isComparisonEnabled() {
        return m_comparison_enabled;
    }

    /**
     * @return CommandStreamCompareOperation Comparison operation
     */
    public CommandStreamCompareOperation getComparisonOperation() {
        return m_comparison_operation;
    }

    /**
     * @return SamplerBorderColor Border colour
     */
    public SamplerBorderColor getBorderColor() {
        return m_border_color;
    }
}
