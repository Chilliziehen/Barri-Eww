package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Assets.AssetIdentifier;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One texture channel of a material. Exactly one reference kind is effective; usage is derived
 * from shader reflection, never guessed from the channel name.
 */
public final class MaterialTextureChannel {
    private final String m_name;
    private final MaterialTextureReferenceKind m_reference_kind;
    private final AssetIdentifier m_asset_identifier;
    private final ResourceHandle m_resource_handle;
    private final String m_frame_semantic;
    private final ResourceRange m_range;
    private final SamplerDescription m_sampler_description;
    private final boolean m_is_required;

    /**
     * @param String name Channel name; non-blank
     * @param MaterialTextureReferenceKind referenceKind Kind of reference this channel carries
     * @param AssetIdentifier assetIdentifier Asset reference, or null for other kinds
     * @param ResourceHandle resourceHandle Logical resource reference, or null
     * @param String frameSemantic Frame semantic name, or null
     * @param ResourceRange range Range used by logical-resource references
     * @param SamplerDescription samplerDescription Sampler state
     * @param boolean isRequired Whether the channel must resolve
     * @throws IllegalArgumentException When the name is blank or exactly one reference is not set
     */
    public MaterialTextureChannel(String name, MaterialTextureReferenceKind referenceKind,
                                  AssetIdentifier assetIdentifier,
                                  ResourceHandle resourceHandle, String frameSemantic,
                                  ResourceRange range, SamplerDescription samplerDescription,
                                  boolean isRequired) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Channel name must not be blank");
        }
        Objects.requireNonNull(referenceKind, "referenceKind");
        int referenceCount = (assetIdentifier == null ? 0 : 1)
                + (resourceHandle == null ? 0 : 1)
                + (frameSemantic == null ? 0 : 1);
        if (referenceCount != 1) {
            throw new IllegalArgumentException(
                    "Exactly one reference kind must be set for channel " + name);
        }
        boolean matchesKind = switch (referenceKind) {
            case ASSET -> assetIdentifier != null;
            case LOGICAL_RESOURCE -> resourceHandle != null;
            case FRAME_SEMANTIC -> frameSemantic != null;
        };
        if (!matchesKind) {
            throw new IllegalArgumentException(
                    "Channel " + name + " carries a reference of another kind");
        }
        if (referenceKind == MaterialTextureReferenceKind.LOGICAL_RESOURCE && range == null) {
            throw new IllegalArgumentException(
                    "Logical resource channels need an explicit range");
        }
        m_name = name;
        m_reference_kind = referenceKind;
        m_asset_identifier = assetIdentifier;
        m_resource_handle = resourceHandle;
        m_frame_semantic = frameSemantic;
        m_range = range;
        m_sampler_description = Objects.requireNonNull(samplerDescription, "samplerDescription");
        m_is_required = isRequired;
    }

    /**
     * @return String Channel name
     */
    public String getName() {
        return m_name;
    }

    /**
     * @return MaterialTextureReferenceKind Kind of reference this channel carries
     */
    public MaterialTextureReferenceKind getReferenceKind() {
        return m_reference_kind;
    }

    /**
     * @return AssetIdentifier Asset reference, or null
     */
    public AssetIdentifier getAssetIdentifier() {
        return m_asset_identifier;
    }

    /**
     * @return ResourceHandle Logical resource reference, or null
     */
    public ResourceHandle getResourceHandle() {
        return m_resource_handle;
    }

    /**
     * @return String Frame semantic name, or null
     */
    public String getFrameSemantic() {
        return m_frame_semantic;
    }

    /**
     * @return ResourceRange Range of a logical-resource reference, or null
     */
    public ResourceRange getRange() {
        return m_range;
    }

    /**
     * @return SamplerDescription Sampler state
     */
    public SamplerDescription getSamplerDescription() {
        return m_sampler_description;
    }

    /**
     * @return boolean Whether the channel must resolve
     */
    public boolean isRequired() {
        return m_is_required;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MaterialTextureChannel otherChannel)) {
            return false;
        }
        return m_name.equals(otherChannel.m_name)
                && m_reference_kind == otherChannel.m_reference_kind
                && java.util.Objects.equals(m_asset_identifier, otherChannel.m_asset_identifier)
                && java.util.Objects.equals(m_resource_handle, otherChannel.m_resource_handle)
                && java.util.Objects.equals(m_frame_semantic, otherChannel.m_frame_semantic)
                && java.util.Objects.equals(m_range, otherChannel.m_range)
                && m_sampler_description.equals(otherChannel.m_sampler_description)
                && m_is_required == otherChannel.m_is_required;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_name, m_reference_kind, m_asset_identifier, m_resource_handle,
                m_frame_semantic, m_range, m_sampler_description, m_is_required);
    }

    @Override
    public String toString() {
        return "MaterialTextureChannel[" + m_name + ", " + m_reference_kind + ", required="
                + m_is_required + "]";
    }
}
