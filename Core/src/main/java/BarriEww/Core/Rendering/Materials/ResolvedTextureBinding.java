package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Resources.ResolvedResourceReference;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; native identifiers are valid only inside the
 * FrameResourceView lease that produced them.
 * One resolved texture binding of a material representation. The sampler identifier is a checked
 * session identity, never a raw handle.
 */
public final class ResolvedTextureBinding {
    private final String m_channel_name;
    private final int m_element_index;
    private final ResolvedResourceReference m_resource_reference;
    private final long m_sampler_identifier;

    /**
     * @param String channelName Shader channel name; non-blank
     * @param int elementIndex Explicit array element; non-negative
     * @param ResolvedResourceReference resourceReference Resolved backing
     * @param long samplerIdentifier Checked sampler identity; positive
     * @throws IllegalArgumentException When the channel, index or sampler identity is invalid
     */
    public ResolvedTextureBinding(String channelName, int elementIndex,
                                  ResolvedResourceReference resourceReference,
                                  long samplerIdentifier) {
        if (channelName == null || channelName.isBlank()) {
            throw new IllegalArgumentException("channelName must not be blank");
        }
        if (elementIndex < 0) {
            throw new IllegalArgumentException(
                    "elementIndex must not be negative: " + elementIndex);
        }
        if (samplerIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "samplerIdentifier must be positive: " + samplerIdentifier);
        }
        m_channel_name = channelName;
        m_element_index = elementIndex;
        m_resource_reference = Objects.requireNonNull(resourceReference, "resourceReference");
        m_sampler_identifier = samplerIdentifier;
    }

    /**
     * @return String Shader channel name
     */
    public String getChannelName() {
        return m_channel_name;
    }

    /**
     * @return int Explicit array element
     */
    public int getElementIndex() {
        return m_element_index;
    }

    /**
     * @return ResolvedResourceReference Resolved backing
     */
    public ResolvedResourceReference getResourceReference() {
        return m_resource_reference;
    }

    /**
     * @return long Checked sampler identity
     */
    public long getSamplerIdentifier() {
        return m_sampler_identifier;
    }
}
