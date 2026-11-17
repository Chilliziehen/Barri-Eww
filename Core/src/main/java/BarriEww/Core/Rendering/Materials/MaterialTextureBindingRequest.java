package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Resources.CanonicalResourceReference;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to publish into a request batch.
 * One texture binding of a material representation: explicit array element, canonical leaf and
 * sampler. Elements are numbered explicitly; map iteration order is never an index.
 */
public final class MaterialTextureBindingRequest {
    private final String m_channel_name;
    private final int m_element_index;
    private final CanonicalResourceReference m_resource_reference;
    private final SamplerDescription m_sampler_description;

    /**
     * @param String channelName Shader channel name; non-blank
     * @param int elementIndex Explicit array element index; non-negative
     * @param CanonicalResourceReference resourceReference Canonical leaf and range
     * @param SamplerDescription samplerDescription Sampler state
     * @throws IllegalArgumentException When the channel is blank or the index is negative
     */
    public MaterialTextureBindingRequest(String channelName, int elementIndex,
                                         CanonicalResourceReference resourceReference,
                                         SamplerDescription samplerDescription) {
        if (channelName == null || channelName.isBlank()) {
            throw new IllegalArgumentException("channelName must not be blank");
        }
        if (elementIndex < 0) {
            throw new IllegalArgumentException(
                    "elementIndex must not be negative: " + elementIndex);
        }
        m_channel_name = channelName;
        m_element_index = elementIndex;
        m_resource_reference = Objects.requireNonNull(resourceReference, "resourceReference");
        m_sampler_description = Objects.requireNonNull(samplerDescription, "samplerDescription");
    }

    /**
     * @return String Shader channel name
     */
    public String getChannelName() {
        return m_channel_name;
    }

    /**
     * @return int Explicit array element index
     */
    public int getElementIndex() {
        return m_element_index;
    }

    /**
     * @return CanonicalResourceReference Canonical leaf and range
     */
    public CanonicalResourceReference getResourceReference() {
        return m_resource_reference;
    }

    /**
     * @return SamplerDescription Sampler state
     */
    public SamplerDescription getSamplerDescription() {
        return m_sampler_description;
    }
}
