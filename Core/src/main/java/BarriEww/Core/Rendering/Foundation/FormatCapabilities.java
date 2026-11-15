package BarriEww.Core.Rendering.Foundation;

/**
 * @note ThreadSafety: Immutable value; safe to share until the device generation changes.
 * Enabled capabilities of one neutral format on the current logical device.
 */
public final class FormatCapabilities {
    private final int m_format_code;
    private final long m_supported_usage_bits;
    private final int m_supported_sample_count_bits;
    private final boolean m_is_filterable;
    private final boolean m_is_comparison_sampled;

    /**
     * @param int formatCode Neutral format code this record describes
     * @param long supportedUsageBits Real tiling and usage bits; must be non-negative
     * @param int supportedSampleCountBits Bit set of supported sample counts
     * @param boolean isFilterable Whether the device filters this format
     * @param boolean isComparisonSampled Whether comparison sampling is supported
     * @throws IllegalArgumentException When the usage bits are negative
     */
    public FormatCapabilities(int formatCode, long supportedUsageBits,
                              int supportedSampleCountBits, boolean isFilterable,
                              boolean isComparisonSampled) {
        if (supportedUsageBits < 0L) {
            throw new IllegalArgumentException(
                    "supportedUsageBits must not be negative: " + supportedUsageBits);
        }
        m_format_code = formatCode;
        m_supported_usage_bits = supportedUsageBits;
        m_supported_sample_count_bits = supportedSampleCountBits;
        m_is_filterable = isFilterable;
        m_is_comparison_sampled = isComparisonSampled;
    }

    /**
     * @return int Neutral format code
     */
    public int getFormatCode() {
        return m_format_code;
    }

    /**
     * @return long Enabled usage bits for this format
     */
    public long getSupportedUsageBits() {
        return m_supported_usage_bits;
    }

    /**
     * @return int Bit set of supported sample counts
     */
    public int getSupportedSampleCountBits() {
        return m_supported_sample_count_bits;
    }

    /**
     * @return boolean Whether filtering is enabled
     */
    public boolean isFilterable() {
        return m_is_filterable;
    }

    /**
     * @return boolean Whether comparison sampling is enabled
     */
    public boolean isComparisonSampled() {
        return m_is_comparison_sampled;
    }

    /**
     * @param long requiredUsageBits Usage bits the caller needs; non-negative
     * @param int sampleCount One required sample count bit
     * @return boolean Whether every requested usage bit is enabled
     */
    public boolean supports(long requiredUsageBits, int sampleCount) {
        if (requiredUsageBits < 0L) {
            return false;
        }
        if ((m_supported_usage_bits & requiredUsageBits) != requiredUsageBits) {
            return false;
        }
        int singleSampleCountBit = sampleCount & -sampleCount;
        if (singleSampleCountBit == 0 || (sampleCount & (sampleCount - 1)) != 0) {
            return false;
        }
        return (m_supported_sample_count_bits & singleSampleCountBit) != 0;
    }
}
