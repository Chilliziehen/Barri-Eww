package BarriEww.Core.Rendering.Resources;

import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.Set;

/**
 * @note ThreadSafety: Implementations are immutable values; safe to share across threads.
 * Complete logical specification of one resource. A description never owns GPU memory and never
 * queries the asset system, the current frame or the device.
 */
public sealed interface ResourceDescription
        permits ImageResourceDescription, BufferResourceDescription, CompositeResourceDescription {

    /**
     * @return ResourceKind Kind this description allocates
     */
    ResourceKind getResourceKind();

    /**
     * @return ResourceOwnership Logical retention policy
     */
    ResourceOwnership getOwnership();

    /**
     * @return Set<ResourceUsage> Immutable declared usage set
     */
    Set<ResourceUsage> getUsage();

    /**
     * @param ResourceRange resourceRange Range that must fit this specification
     * @throws IllegalArgumentException When the range kind, aspect or extent does not fit
     */
    void validateRange(ResourceRange resourceRange);
}
