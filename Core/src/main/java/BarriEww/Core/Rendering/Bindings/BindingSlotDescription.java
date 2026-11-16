package BarriEww.Core.Rendering.Bindings;

import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One declared descriptor binding of a pipeline layout.
 */
public final class BindingSlotDescription {
    private final String m_channel_name;
    private final int m_set_index;
    private final int m_binding_index;
    private final int m_element_count;
    private final DescriptorKind m_descriptor_kind;
    private final Set<ShaderStage> m_visible_stages;
    private final BindingFrequency m_frequency;
    private final boolean m_is_optional;

    /**
     * @param String channelName Shader channel name; non-blank
     * @param int setIndex Descriptor set index; non-negative
     * @param int bindingIndex Binding index inside that set; non-negative
     * @param int elementCount Descriptor count; positive
     * @param DescriptorKind descriptorKind Kind of descriptor
     * @param Set<ShaderStage> visibleStages Stages that see this binding; non-empty
     * @param BindingFrequency frequency How often the binding changes
     * @param boolean isOptional Whether the binding may be absent
     * @throws IllegalArgumentException When an index, count or stage set is invalid
     */
    public BindingSlotDescription(String channelName, int setIndex, int bindingIndex,
                                  int elementCount, DescriptorKind descriptorKind,
                                  Set<ShaderStage> visibleStages, BindingFrequency frequency,
                                  boolean isOptional) {
        if (channelName == null || channelName.isBlank()) {
            throw new IllegalArgumentException("channelName must not be blank");
        }
        if (setIndex < 0 || bindingIndex < 0) {
            throw new IllegalArgumentException("Set and binding indices must not be negative");
        }
        if (elementCount <= 0) {
            throw new IllegalArgumentException("elementCount must be positive: " + elementCount);
        }
        Set<ShaderStage> copiedStages = Set.copyOf(
                Objects.requireNonNull(visibleStages, "visibleStages"));
        if (copiedStages.isEmpty()) {
            throw new IllegalArgumentException("visibleStages must not be empty");
        }
        m_channel_name = channelName;
        m_set_index = setIndex;
        m_binding_index = bindingIndex;
        m_element_count = elementCount;
        m_descriptor_kind = Objects.requireNonNull(descriptorKind, "descriptorKind");
        m_visible_stages = copiedStages;
        m_frequency = Objects.requireNonNull(frequency, "frequency");
        m_is_optional = isOptional;
    }

    /**
     * @return String Shader channel name
     */
    public String getChannelName() {
        return m_channel_name;
    }

    /**
     * @return int Descriptor set index
     */
    public int getSetIndex() {
        return m_set_index;
    }

    /**
     * @return int Binding index inside that set
     */
    public int getBindingIndex() {
        return m_binding_index;
    }

    /**
     * @return int Descriptor count
     */
    public int getElementCount() {
        return m_element_count;
    }

    /**
     * @return DescriptorKind Kind of descriptor
     */
    public DescriptorKind getDescriptorKind() {
        return m_descriptor_kind;
    }

    /**
     * @return Set<ShaderStage> Immutable stages that see this binding
     */
    public Set<ShaderStage> getVisibleStages() {
        return m_visible_stages;
    }

    /**
     * @return BindingFrequency How often the binding changes
     */
    public BindingFrequency getFrequency() {
        return m_frequency;
    }

    /**
     * @return boolean Whether the binding may be absent
     */
    public boolean isOptional() {
        return m_is_optional;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BindingSlotDescription otherSlot)) {
            return false;
        }
        return m_channel_name.equals(otherSlot.m_channel_name)
                && m_set_index == otherSlot.m_set_index
                && m_binding_index == otherSlot.m_binding_index
                && m_element_count == otherSlot.m_element_count
                && m_descriptor_kind == otherSlot.m_descriptor_kind
                && m_visible_stages.equals(otherSlot.m_visible_stages)
                && m_frequency == otherSlot.m_frequency
                && m_is_optional == otherSlot.m_is_optional;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_channel_name, m_set_index, m_binding_index, m_element_count,
                m_descriptor_kind, m_visible_stages, m_frequency, m_is_optional);
    }

    @Override
    public String toString() {
        return "BindingSlotDescription[" + m_channel_name + ", set=" + m_set_index + ", binding="
                + m_binding_index + ", count=" + m_element_count + ", " + m_descriptor_kind + "]";
    }
}
