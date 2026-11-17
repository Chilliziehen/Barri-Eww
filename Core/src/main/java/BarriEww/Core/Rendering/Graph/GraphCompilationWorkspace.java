package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @note ThreadSafety: Compiler-thread private; never published.
 * Mutable analyzer state of one compile. Nothing here escapes before a complete frame plan exists.
 */
final class GraphCompilationWorkspace {
    final FrozenGraph m_frozen_graph;
    final DeviceCapabilities m_device_capabilities;
    final RenderingLimits m_limits;
    final long[] m_pass_identifiers;
    final Map<Long, Integer> m_pass_index_by_identifier = new LinkedHashMap<>();
    final List<PlannedPass> m_live_passes = new ArrayList<>();
    final List<Long> m_culled_pass_identifiers = new ArrayList<>();
    final List<PlannedResourceUse> m_resource_uses = new ArrayList<>();
    final List<PassDependency> m_dependencies = new ArrayList<>();
    final List<SynchronizationRequirement> m_synchronization_requirements = new ArrayList<>();
    final List<ResourceLifetime> m_resource_lifetimes = new ArrayList<>();
    final List<GraphOutputDeclaration> m_output_declarations = new ArrayList<>();
    final Map<ResourceHandle, List<ResourceRange>> m_valid_ranges = new LinkedHashMap<>();
    final Map<ResourceHandle, List<Long>> m_writers_by_resource = new LinkedHashMap<>();
    final Map<ResourceHandle, List<Long>> m_readers_by_resource = new LinkedHashMap<>();
    final Map<ResourceHandle, List<Long>> m_value_predecessors = new LinkedHashMap<>();
    final Map<ResourceHandle, Integer> m_first_use_index = new LinkedHashMap<>();
    final Map<ResourceHandle, Integer> m_last_use_index = new LinkedHashMap<>();
    final Map<Long, List<Long>> m_incoming_by_pass = new LinkedHashMap<>();
    final List<PlannedResourceUse> m_pending_uses = new ArrayList<>();

    GraphCompilationWorkspace(FrozenGraph frozenGraph, DeviceCapabilities deviceCapabilities,
                              RenderingLimits renderingLimits) {
        m_frozen_graph = frozenGraph;
        m_device_capabilities = deviceCapabilities;
        m_limits = renderingLimits;
        List<RenderPassNode> passNodes = frozenGraph.getGraphDefinition().getPassNodes();
        m_pass_identifiers = new long[passNodes.size()];
        for (int passIndex = 0; passIndex < passNodes.size(); passIndex++) {
            m_pass_identifiers[passIndex] = passNodes.get(passIndex).getPassIdentifier();
            m_pass_index_by_identifier.put(m_pass_identifiers[passIndex], passIndex);
        }
    }
}
