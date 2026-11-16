package BarriEww.Core.Rendering.Bindings;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Complete descriptor layout of one shader interface, including its push constant range.
 */
public final class BindingLayoutDescription {
    private static final int m_maximum_push_constant_byte_size = 128;

    private final long m_interface_version;
    private final List<BindingSlotDescription> m_slots;
    private final int m_push_constant_byte_size;
    private final Set<ShaderStage> m_push_constant_stages;

    /**
     * @param long interfaceVersion Shader interface version; positive
     * @param List<BindingSlotDescription> slots Declared binding slots with unique set/binding
     * @param int pushConstantByteSize Push constant range size; non-negative, multiple of four
     * @param Set<ShaderStage> pushConstantStages Stages that see the push range
     * @throws IllegalArgumentException When the interface, slots or push range are invalid
     */
    public BindingLayoutDescription(long interfaceVersion, List<BindingSlotDescription> slots,
                                    int pushConstantByteSize,
                                    Set<ShaderStage> pushConstantStages) {
        if (interfaceVersion <= 0L) {
            throw new IllegalArgumentException(
                    "interfaceVersion must be positive: " + interfaceVersion);
        }
        List<BindingSlotDescription> copiedSlots = List.copyOf(
                Objects.requireNonNull(slots, "slots"));
        Set<String> observedBindings = new HashSet<>();
        for (BindingSlotDescription slot : copiedSlots) {
            String bindingKey = slot.getSetIndex() + "/" + slot.getBindingIndex();
            if (!observedBindings.add(bindingKey)) {
                throw new IllegalArgumentException(
                        "Duplicate set/binding pair: " + bindingKey);
            }
        }
        if (pushConstantByteSize < 0 || pushConstantByteSize % 4 != 0
                || pushConstantByteSize > m_maximum_push_constant_byte_size) {
            throw new IllegalArgumentException("pushConstantByteSize must be a multiple of four in"
                    + " [0, 128]: " + pushConstantByteSize);
        }
        Set<ShaderStage> copiedPushStages = Set.copyOf(
                Objects.requireNonNull(pushConstantStages, "pushConstantStages"));
        if (pushConstantByteSize > 0 && copiedPushStages.isEmpty()) {
            throw new IllegalArgumentException(
                    "A non-empty push range needs at least one visible stage");
        }
        m_interface_version = interfaceVersion;
        m_slots = copiedSlots;
        m_push_constant_byte_size = pushConstantByteSize;
        m_push_constant_stages = copiedPushStages;
    }

    /**
     * @return long Shader interface version
     */
    public long getInterfaceVersion() {
        return m_interface_version;
    }

    /**
     * @return List<BindingSlotDescription> Immutable declared binding slots
     */
    public List<BindingSlotDescription> getSlots() {
        return m_slots;
    }

    /**
     * @return int Push constant range size in bytes
     */
    public int getPushConstantByteSize() {
        return m_push_constant_byte_size;
    }

    /**
     * @return Set<ShaderStage> Immutable stages that see the push range
     */
    public Set<ShaderStage> getPushConstantStages() {
        return m_push_constant_stages;
    }
}
