package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One resource a shader usage actually reads or writes, derived from reflection rather than from a
 * channel name guess.
 */
public final class ShaderResourceRequirement {
    private final String m_channel_name;
    private final AccessMode m_access_mode;
    private final ResourceUsage m_usage;
    private final boolean m_is_optional;

    /**
     * @param String channelName Shader channel name; non-blank
     * @param AccessMode accessMode Declared access of that channel
     * @param ResourceUsage usage Logical usage the access implies
     * @param boolean isOptional Whether the requirement may be absent
     * @throws IllegalArgumentException When the channel name is blank
     */
    public ShaderResourceRequirement(String channelName, AccessMode accessMode,
                                     ResourceUsage usage, boolean isOptional) {
        if (channelName == null || channelName.isBlank()) {
            throw new IllegalArgumentException("channelName must not be blank");
        }
        m_channel_name = channelName;
        m_access_mode = Objects.requireNonNull(accessMode, "accessMode");
        m_usage = Objects.requireNonNull(usage, "usage");
        m_is_optional = isOptional;
    }

    /**
     * @return String Shader channel name
     */
    public String getChannelName() {
        return m_channel_name;
    }

    /**
     * @return AccessMode Declared access
     */
    public AccessMode getAccessMode() {
        return m_access_mode;
    }

    /**
     * @return ResourceUsage Logical usage the access implies
     */
    public ResourceUsage getUsage() {
        return m_usage;
    }

    /**
     * @return boolean Whether the requirement may be absent
     */
    public boolean isOptional() {
        return m_is_optional;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ShaderResourceRequirement otherRequirement)) {
            return false;
        }
        return m_channel_name.equals(otherRequirement.m_channel_name)
                && m_access_mode == otherRequirement.m_access_mode
                && m_usage == otherRequirement.m_usage
                && m_is_optional == otherRequirement.m_is_optional;
    }

    @Override
    public int hashCode() {
        return Objects.hash(m_channel_name, m_access_mode, m_usage, m_is_optional);
    }

    @Override
    public String toString() {
        return "ShaderResourceRequirement[" + m_channel_name + ", " + m_access_mode + ", "
                + m_usage + ", optional=" + m_is_optional + "]";
    }
}
