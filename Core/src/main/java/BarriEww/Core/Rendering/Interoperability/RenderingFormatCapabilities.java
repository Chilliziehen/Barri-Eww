package BarriEww.Core.Rendering.Interoperability;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Capabilities of one neutral image format, as reported by FormatCapabilities32. Booleans are
 * transmitted as zero or one and never inferred from sample counts.
 */
public final class RenderingFormatCapabilities {
    private final int m_format_code;
    private final int m_supported_sample_count_bits;
    private final long m_supported_usage_bits;
    private final boolean m_is_filterable;
    private final boolean m_is_comparison_sampled;

    public RenderingFormatCapabilities(int formatCode, int supportedSampleCountBits,
                                       long supportedUsageBits, boolean isFilterable,
                                       boolean isComparisonSampled) {
        m_format_code = formatCode;
        m_supported_sample_count_bits = supportedSampleCountBits;
        m_supported_usage_bits = supportedUsageBits;
        m_is_filterable = isFilterable;
        m_is_comparison_sampled = isComparisonSampled;
    }

    public int getFormatCode() {
        return m_format_code;
    }

    public int getSupportedSampleCountBits() {
        return m_supported_sample_count_bits;
    }

    public long getSupportedUsageBits() {
        return m_supported_usage_bits;
    }

    public boolean isFilterable() {
        return m_is_filterable;
    }

    public boolean isComparisonSampled() {
        return m_is_comparison_sampled;
    }
}
