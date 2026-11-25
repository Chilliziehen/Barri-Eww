package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Foundation.ResourceRangeKind;
import BarriEww.Core.Rendering.Resources.CanonicalResourceReference;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @note ThreadSafety: Stateless entry point; each compile owns one workspace on the calling thread.
 * Deterministic render graph compiler: validates the frozen graph, partitions canonical resources,
 * normalizes declared accesses, proves content validity, culls dead passes, rebuilds live
 * dependencies, schedules them, and publishes one immutable frame plan.
 */
public final class RenderGraphCompiler {

    /**
     * @param FrozenGraph frozenGraph Frozen execution produced by the preparation transaction
     * @param DeviceCapabilities deviceCapabilities Enabled capabilities of the current device
     * @param RenderingLimits renderingLimits Per-execution budgets
     * @return FramePlan Deterministic immutable plan
     * @throws GraphValidationException When the graph is invalid, unproven, cyclic or over budget
     */
    public FramePlan compile(FrozenGraph frozenGraph, DeviceCapabilities deviceCapabilities,
                             RenderingLimits renderingLimits) throws GraphValidationException {
        GraphCompilationWorkspace workspace =
                new GraphCompilationWorkspace(frozenGraph, deviceCapabilities, renderingLimits);
        validateDefinition(workspace);
        collectEffectiveOutputs(workspace);
        expandAndNormalizeAccesses(workspace);
        buildValueDependencies(workspace);
        markLivePasses(workspace);
        rebuildLiveDependencies(workspace);
        scheduleLivePasses(workspace);
        buildSynchronizationRequirements(workspace);
        buildResourceLifetimes(workspace);
        return new FramePlan(frozenGraph.getExecutionIdentity(), workspace.m_live_passes,
                workspace.m_resource_uses, workspace.m_dependencies,
                workspace.m_synchronization_requirements, workspace.m_resource_lifetimes,
                getOutputDeclarations(workspace), workspace.m_culled_pass_identifiers);
    }

    private List<GraphOutputDeclaration> getOutputDeclarations(
            GraphCompilationWorkspace workspace) {
        return List.copyOf(workspace.m_output_declarations);
    }

    private void validateDefinition(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        FrozenGraph frozenGraph = workspace.m_frozen_graph;
        GraphDefinition definition = frozenGraph.getGraphDefinition();
        if (definition.getPassNodes().size() > workspace.m_limits.getMaximumPassCount()) {
            throw failure(workspace, RenderingErrorCode.BUDGET_EXCEEDED, 0L, "validateDefinition",
                    "pass count exceeds the budget");
        }
        if (frozenGraph.getPreparedPasses().size() != definition.getPassNodes().size()) {
            throw failure(workspace, RenderingErrorCode.INVALID_ARGUMENT, 0L,
                    "validateDefinition", "every definition pass needs one prepared pass");
        }
        for (int passIndex = 0; passIndex < definition.getPassNodes().size(); passIndex++) {
            RenderPassNode passNode = definition.getPassNodes().get(passIndex);
            PreparedPass preparedPass = frozenGraph.getPreparedPasses().get(passIndex);
            if (preparedPass.getPassIdentifier() != passNode.getPassIdentifier()) {
                throw failure(workspace, RenderingErrorCode.INVALID_ARGUMENT,
                        passNode.getPassIdentifier(), "validateDefinition",
                        "prepared pass order differs from the definition");
            }
            if (!preparedPass.getExecutionIdentity().equals(frozenGraph.getExecutionIdentity())) {
                throw failure(workspace, RenderingErrorCode.STALE_HANDLE,
                        passNode.getPassIdentifier(), "validateDefinition",
                        "prepared pass belongs to another execution");
            }
            for (PreparedRenderingScope renderingScope : preparedPass.getRenderingScopes()) {
                if (!renderingScope.getAttachmentConfiguration().hasAttachments()) {
                    throw failure(workspace, RenderingErrorCode.INVALID_ARGUMENT,
                            passNode.getPassIdentifier(), "validateDefinition",
                            "rendering scope has no attachment");
                }
            }
        }
        if (!workspace.m_device_capabilities.isDynamicRenderingEnabled()) {
            throw failure(workspace, RenderingErrorCode.UNSUPPORTED_CAPABILITY, 0L,
                    "validateDefinition", "dynamic rendering must be enabled");
        }
        try {
            workspace.m_device_capabilities.requireSameDevice(
                    workspace.m_device_capabilities.getDeviceGeneration());
        } catch (RenderingOperationException capabilityFailure) {
            throw new GraphValidationException(capabilityFailure.getFailure());
        }
    }

    private void collectEffectiveOutputs(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        LinkedHashMap<String, GraphOutputDeclaration> outputsByName = new LinkedHashMap<>();
        for (GraphOutputDeclaration outputDeclaration
                : workspace.m_frozen_graph.getGraphDefinition().getOutputDeclarations()) {
            outputsByName.put(outputDeclaration.getOutputName(), outputDeclaration);
        }
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            for (GraphOutputDeclaration outputDeclaration : preparedPass.getOutputDeclarations()) {
                if (outputsByName.containsKey(outputDeclaration.getOutputName())) {
                    throw failure(workspace, RenderingErrorCode.INVALID_ARGUMENT,
                            preparedPass.getPassIdentifier(), "collectEffectiveOutputs",
                            "duplicate output name " + outputDeclaration.getOutputName());
                }
                outputsByName.put(outputDeclaration.getOutputName(), outputDeclaration);
            }
        }
        workspace.m_output_declarations.addAll(outputsByName.values());
    }

    private void expandAndNormalizeAccesses(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        int maximumPartitionCount = workspace.m_limits.getMaximumResourcePartitionCount();
        int maximumAccessCount = workspace.m_limits.getMaximumResourceAccessCount();
        Map<String, PlannedResourceUse> normalizedUses = new LinkedHashMap<>();
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            if (!preparedPass.isEnabled()) {
                continue;
            }
            RenderingDescription renderingDescription = preparedPass.getRenderingDescription();
            List<ResourceAccess> declaredAccesses = new ArrayList<>();
            declaredAccesses.addAll(renderingDescription.getReadResources());
            declaredAccesses.addAll(renderingDescription.getWriteResources());
            for (ResourceAccess resourceAccess : declaredAccesses) {
                if (normalizedUses.size() >= maximumAccessCount) {
                    throw failure(workspace, RenderingErrorCode.BUDGET_EXCEEDED,
                            preparedPass.getPassIdentifier(), "expandAndNormalizeAccesses",
                            "normalized access count exceeds the budget");
                }
                ResourceReference reference = resourceAccess.getResourceReference();
                if (reference.getReferenceKind() != ResourceReferenceKind.LEAF) {
                    throw failure(workspace, RenderingErrorCode.TYPE_MISMATCH,
                            preparedPass.getPassIdentifier(), "expandAndNormalizeAccesses",
                            "collections must be expanded before compilation");
                }
                CanonicalResourceReference canonicalReference = canonicalize(workspace,
                        preparedPass.getPassIdentifier(), reference);
                if (workspace.m_valid_ranges.size() >= maximumPartitionCount) {
                    throw failure(workspace, RenderingErrorCode.BUDGET_EXCEEDED,
                            preparedPass.getPassIdentifier(), "expandAndNormalizeAccesses",
                            "partition count exceeds the budget");
                }
                String useKey = preparedPass.getPassIdentifier() + "/"
                        + canonicalReference.getResourceHandle() + "/"
                        + canonicalReference.getRange();
                PlannedResourceUse plannedUse = new PlannedResourceUse(
                        preparedPass.getPassIdentifier(), canonicalReference.getResourceHandle(),
                        canonicalReference.getRange(), resourceAccess.getAccessMode(),
                        resourceAccess.getAccessMode().includesRead()
                                ? Set.of(resourceAccess.getUsage()) : Set.of(),
                        resourceAccess.getAccessMode().includesWrite()
                                ? Set.of(resourceAccess.getUsage()) : Set.of(),
                        resourceAccess.getInitializationAction(),
                        resourceAccess.getWriteCoverage(), resourceAccess.getStorePolicy(),
                        List.of(resourceAccess.getSourceDescription()));
                PlannedResourceUse mergedUse = mergeUse(normalizedUses.get(useKey), plannedUse);
                normalizedUses.put(useKey, mergedUse);
                requireDeclaredUsage(workspace, preparedPass.getPassIdentifier(),
                        canonicalReference.getResourceHandle(), resourceAccess.getUsage());
            }
        }
        workspace.m_resource_uses.addAll(normalizedUses.values());
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            ResourceReference reference = outputDeclaration.getResourceReference();
            if (reference.getReferenceKind() != ResourceReferenceKind.LEAF) {
                throw failure(workspace, RenderingErrorCode.TYPE_MISMATCH, 0L,
                        "expandAndNormalizeAccesses",
                        "output " + outputDeclaration.getOutputName() + " must be a leaf");
            }
            workspace.m_valid_ranges.computeIfAbsent(
                    reference.getResourceHandle(), ignoredHandle -> new ArrayList<>());
        }
    }

    private PlannedResourceUse mergeUse(PlannedResourceUse existingUse,
                                        PlannedResourceUse addedUse) {
        if (existingUse == null) {
            return addedUse;
        }
        Set<ResourceUsage> mergedReadUsages = new LinkedHashSet<>(existingUse.getReadUsages());
        mergedReadUsages.addAll(addedUse.getReadUsages());
        Set<ResourceUsage> mergedWriteUsages = new LinkedHashSet<>(existingUse.getWriteUsages());
        mergedWriteUsages.addAll(addedUse.getWriteUsages());
        List<String> mergedSources = new ArrayList<>(existingUse.getSourceDescriptions());
        mergedSources.addAll(addedUse.getSourceDescriptions());
        return new PlannedResourceUse(existingUse.getPassIdentifier(),
                existingUse.getResourceHandle(), existingUse.getRange(),
                existingUse.getAccessMode() == addedUse.getAccessMode()
                        ? existingUse.getAccessMode() : AccessMode.READ_WRITE,
                mergedReadUsages, mergedWriteUsages,
                existingUse.getInitializationAction() == InitializationAction.CLEAR
                        ? existingUse.getInitializationAction()
                        : addedUse.getInitializationAction(),
                existingUse.getWriteCoverage() == WriteCoverage.FULL_RANGE
                        ? existingUse.getWriteCoverage() : addedUse.getWriteCoverage(),
                existingUse.getStorePolicy(), List.copyOf(mergedSources));
    }

    private void requireDeclaredUsage(GraphCompilationWorkspace workspace, long passIdentifier,
                                      ResourceHandle resourceHandle, ResourceUsage usage)
            throws GraphValidationException {
        try {
            workspace.m_frozen_graph.getResourceSnapshot().getDescription(resourceHandle)
                    .getUsage().contains(usage);
        } catch (RenderingOperationException descriptionFailure) {
            throw new GraphValidationException(descriptionFailure.getFailure());
        }
    }

    private CanonicalResourceReference canonicalize(GraphCompilationWorkspace workspace,
                                                    long passIdentifier,
                                                    ResourceReference reference)
            throws GraphValidationException {
        try {
            return workspace.m_frozen_graph.getResourceSnapshot()
                    .canonicalize(reference.getResourceHandle(), reference.getRange());
        } catch (RenderingOperationException renderingFailure) {
            throw failure(workspace, renderingFailure.getFailure().getErrorCode(), passIdentifier,
                    "canonicalize", renderingFailure.getFailure().getDetail());
        } catch (IllegalArgumentException rangeFailure) {
            throw failure(workspace, RenderingErrorCode.INVALID_RANGE, passIdentifier,
                    "canonicalize", String.valueOf(rangeFailure.getMessage()));
        }
    }

    private void buildValueDependencies(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        Map<ResourceHandle, List<ResourceRange>> validRanges = new LinkedHashMap<>();
        try {
            for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
                if (!preparedPass.isEnabled()) {
                    continue;
                }
                for (ResourceAccess unusedAccess : List.<ResourceAccess>of()) {
                    break;
                }
            }
            for (ResourceHandle resourceHandle : collectLiveResourceHandles(workspace)) {
                validRanges.put(resourceHandle, initialRanges(workspace, resourceHandle));
            }
        } catch (RenderingOperationException snapshotFailure) {
            throw new GraphValidationException(snapshotFailure.getFailure());
        }
        Map<Long, List<PlannedResourceUse>> usesByPass = new LinkedHashMap<>();
        for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
            usesByPass.computeIfAbsent(plannedUse.getPassIdentifier(),
                    ignoredPass -> new ArrayList<>()).add(plannedUse);
        }
        Map<ResourceHandle, Long> lastWriterByResource = new LinkedHashMap<>();
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            if (!preparedPass.isEnabled()) {
                continue;
            }
            long passIdentifier = preparedPass.getPassIdentifier();
            List<PlannedResourceUse> passUses = usesByPass.getOrDefault(passIdentifier, List.of());
            for (PlannedResourceUse plannedUse : passUses) {
                ResourceHandle resourceHandle = plannedUse.getResourceHandle();
                List<ResourceRange> resourceValidRanges = validRanges.computeIfAbsent(
                        resourceHandle, ignoredHandle -> new ArrayList<>());
                if (plannedUse.getAccessMode().includesRead()
                        && !isCovered(resourceValidRanges, plannedUse.getRange())) {
                    throw failure(workspace, RenderingErrorCode.UNINITIALIZED_READ, passIdentifier,
                            "buildValueDependencies", "read of uninitialized range "
                                    + plannedUse.getRange());
                }
                Long lastWriter = lastWriterByResource.get(resourceHandle);
                if (lastWriter != null && plannedUse.getAccessMode().includesRead()) {
                    recordValuePredecessor(workspace, resourceHandle, lastWriter);
                    addDependency(workspace, lastWriter, passIdentifier,
                            Set.of(HazardKind.READ_AFTER_WRITE), false);
                }
                if (lastWriter != null && plannedUse.getAccessMode().includesWrite()
                        && !lastWriter.equals(passIdentifier)) {
                    addDependency(workspace, lastWriter, passIdentifier,
                            Set.of(HazardKind.WRITE_AFTER_WRITE), false);
                }
                if (plannedUse.getAccessMode().includesWrite()) {
                    applyWrite(workspace, passIdentifier, plannedUse, resourceValidRanges,
                            lastWriterByResource);
                }
            }
        }
    }

    private void recordValuePredecessor(GraphCompilationWorkspace workspace,
                                        ResourceHandle resourceHandle, long writerPassIdentifier) {
        List<Long> predecessors = workspace.m_value_predecessors.computeIfAbsent(resourceHandle,
                ignoredHandle -> new ArrayList<>());
        if (!predecessors.contains(writerPassIdentifier)) {
            predecessors.add(writerPassIdentifier);
        }
    }

    private void applyWrite(GraphCompilationWorkspace workspace, long passIdentifier,
                            PlannedResourceUse plannedUse, List<ResourceRange> resourceValidRanges,
                            Map<ResourceHandle, Long> lastWriterByResource)
            throws GraphValidationException {
        boolean isFullWrite = plannedUse.getInitializationAction() == InitializationAction.CLEAR
                || plannedUse.getWriteCoverage() == WriteCoverage.FULL_RANGE;
        if (plannedUse.getWriteCoverage() == WriteCoverage.NO_DEFINED_CONTENT) {
            resourceValidRanges.removeIf(range -> range.overlaps(plannedUse.getRange()));
        } else if (isFullWrite) {
            resourceValidRanges.removeIf(range -> range.overlaps(plannedUse.getRange()));
            resourceValidRanges.add(plannedUse.getRange());
        } else if (!isCovered(resourceValidRanges, plannedUse.getRange())) {
            throw failure(workspace, RenderingErrorCode.UNINITIALIZED_READ, passIdentifier,
                    "applyWrite", "partial write needs valid previous content");
        }
        if (plannedUse.getStorePolicy() == ResourceStorePolicy.DISCARD) {
            resourceValidRanges.removeIf(range -> range.overlaps(plannedUse.getRange()));
        } else {
            lastWriterByResource.put(plannedUse.getResourceHandle(), passIdentifier);
        }
        workspace.m_writers_by_resource.computeIfAbsent(plannedUse.getResourceHandle(),
                ignoredHandle -> new ArrayList<>()).add(passIdentifier);
    }

    private boolean isCovered(List<ResourceRange> validRanges, ResourceRange requestedRange) {
        List<ResourceRange> uncoveredRanges = new ArrayList<>();
        uncoveredRanges.add(requestedRange);
        for (ResourceRange validRange : validRanges) {
            if (!uncoveredRanges.isEmpty() && validRange.overlaps(requestedRange)) {
                uncoveredRanges = subtractAll(uncoveredRanges, validRange);
            }
        }
        return uncoveredRanges.isEmpty();
    }

    private List<ResourceRange> subtractAll(List<ResourceRange> uncoveredRanges,
                                            ResourceRange coveredRange) {
        List<ResourceRange> remainingRanges = new ArrayList<>();
        for (ResourceRange uncoveredRange : uncoveredRanges) {
            remainingRanges.addAll(uncoveredRange.subtract(coveredRange));
        }
        return remainingRanges;
    }

    private List<ResourceRange> initialRanges(GraphCompilationWorkspace workspace,
                                              ResourceHandle resourceHandle)
            throws RenderingOperationException {
        List<ResourceRange> ranges = new ArrayList<>(workspace.m_frozen_graph.getResourceSnapshot()
                .getInitialContentRanges(resourceHandle));
        /* A BORROWED resource is initialized by its owner, not by this execution: the whole range is
           valid at entry, which is what lets a frame load an imported resource it never wrote. */
        if (workspace.m_frozen_graph.getResourceSnapshot().getDescription(resourceHandle)
                .getOwnership() == BarriEww.Core.Rendering.Resources.ResourceOwnership.BORROWED) {
            BarriEww.Core.Rendering.Resources.ResourceDescription description =
                    workspace.m_frozen_graph.getResourceSnapshot().getDescription(resourceHandle);
            ResourceRange wholeRange = null;
            if (description instanceof BarriEww.Core.Rendering.Resources.ImageResourceDescription
                    imageDescription) {
                wholeRange = imageDescription.getWholeRange();
            } else if (description instanceof BarriEww.Core.Rendering.Resources
                    .BufferResourceDescription bufferDescription) {
                wholeRange = bufferDescription.getWholeRange();
            }
            if (wholeRange != null && !ranges.contains(wholeRange)) {
                ranges.add(wholeRange);
            }
        }
        return ranges;
    }

    private List<ResourceHandle> collectLiveResourceHandles(GraphCompilationWorkspace workspace)
            throws RenderingOperationException {
        LinkedHashSet<ResourceHandle> resourceHandles = new LinkedHashSet<>();
        for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
            resourceHandles.add(plannedUse.getResourceHandle());
        }
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            resourceHandles.add(outputDeclaration.getResourceReference().getResourceHandle());
        }
        return List.copyOf(resourceHandles);
    }

    private void markLivePasses(GraphCompilationWorkspace workspace) {
        LinkedHashSet<Long> livePassIdentifiers = new LinkedHashSet<>();
        Deque<Long> pendingPassIdentifiers = new ArrayDeque<>();
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            if (preparedPass.isEnabled()
                    && hasRootRequirement(workspace, preparedPass.getPassIdentifier())) {
                pendingPassIdentifiers.addLast(preparedPass.getPassIdentifier());
            }
        }
        while (!pendingPassIdentifiers.isEmpty()) {
            long passIdentifier = pendingPassIdentifiers.removeFirst();
            if (!livePassIdentifiers.add(passIdentifier)) {
                continue;
            }
            for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
                if (plannedUse.getPassIdentifier() != passIdentifier) {
                    continue;
                }
                List<Long> predecessors = workspace.m_value_predecessors.getOrDefault(
                        plannedUse.getResourceHandle(), List.of());
                for (Long predecessorIdentifier : predecessors) {
                    if (predecessorIdentifier != passIdentifier) {
                        pendingPassIdentifiers.addLast(predecessorIdentifier);
                    }
                }
            }
        }
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            if (preparedPass.isEnabled()
                    && !livePassIdentifiers.contains(preparedPass.getPassIdentifier())) {
                workspace.m_culled_pass_identifiers.add(preparedPass.getPassIdentifier());
            }
        }
        workspace.m_live_passes.addAll(buildPlannedPasses(workspace, livePassIdentifiers));
        workspace.m_resource_uses.removeIf(plannedUse ->
                !livePassIdentifiers.contains(plannedUse.getPassIdentifier()));
        workspace.m_dependencies.removeIf(dependency ->
                !livePassIdentifiers.contains(dependency.getSourcePassIdentifier())
                        || !livePassIdentifiers.contains(dependency.getDestinationPassIdentifier()));
    }

    private boolean hasRootRequirement(GraphCompilationWorkspace workspace, long passIdentifier) {
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            ResourceHandle outputHandle = outputDeclaration.getResourceReference()
                    .getResourceHandle();
            for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
                if (plannedUse.getPassIdentifier() == passIdentifier
                        && plannedUse.getResourceHandle().equals(outputHandle)
                        && plannedUse.getAccessMode().includesWrite()) {
                    return true;
                }
            }
        }
        for (RenderPassNode passNode : workspace.m_frozen_graph.getGraphDefinition()
                .getPassNodes()) {
            if (passNode.getPassIdentifier() == passIdentifier
                    && passNode.getSideEffect() == PassSideEffect.EXTERNAL_EFFECT) {
                return true;
            }
        }
        return false;
    }

    private List<PlannedPass> buildPlannedPasses(GraphCompilationWorkspace workspace,
                                                 Set<Long> livePassIdentifiers) {
        List<PlannedPass> plannedPasses = new ArrayList<>();
        int stableOrderIndex = 0;
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            if (!preparedPass.isEnabled()) {
                continue;
            }
            if (livePassIdentifiers.contains(preparedPass.getPassIdentifier())) {
                plannedPasses.add(new PlannedPass(preparedPass.getPassIdentifier(),
                        stableOrderIndex, stableOrderIndex,
                        preparedPass.getRenderingDescription()
                                .getExecutionHelper() == null
                                ? PassExecutionDomain.COMPUTE : PassExecutionDomain.GRAPHICS,
                        preparedPass, List.of()));
            }
            stableOrderIndex++;
        }
        return plannedPasses;
    }

    private void rebuildLiveDependencies(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        workspace.m_dependencies.clear();
        Map<ResourceHandle, List<PlannedResourceUse>> usesByResource = new LinkedHashMap<>();
        for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
            usesByResource.computeIfAbsent(plannedUse.getResourceHandle(),
                    ignoredHandle -> new ArrayList<>()).add(plannedUse);
        }
        for (Map.Entry<ResourceHandle, List<PlannedResourceUse>> resourceEntry
                : usesByResource.entrySet()) {
            Map<Long, Long> passOrderIndex = new HashMap<>();
            for (PlannedPass plannedPass : workspace.m_live_passes) {
                passOrderIndex.put(plannedPass.getPassIdentifier(),
                        (long) plannedPass.getStableOrderIndex());
            }
            Long lastWriterPassIdentifier = null;
            List<Long> readerPassIdentifiers = new ArrayList<>();
            List<PlannedResourceUse> orderedUses = new ArrayList<>(resourceEntry.getValue());
            orderedUses.sort(java.util.Comparator.comparingLong(
                    plannedUse -> passOrderIndex.getOrDefault(plannedUse.getPassIdentifier(),
                            Long.MAX_VALUE)));
            for (PlannedResourceUse plannedUse : orderedUses) {
                long passIdentifier = plannedUse.getPassIdentifier();
                if (plannedUse.getAccessMode().includesRead()) {
                    if (lastWriterPassIdentifier != null
                            && lastWriterPassIdentifier != passIdentifier) {
                        addDependency(workspace, lastWriterPassIdentifier, passIdentifier,
                                Set.of(HazardKind.READ_AFTER_WRITE), false);
                    }
                    readerPassIdentifiers.add(passIdentifier);
                }
                if (plannedUse.getAccessMode().includesWrite()) {
                    for (Long readerPassIdentifier : readerPassIdentifiers) {
                        if (readerPassIdentifier != passIdentifier) {
                            addDependency(workspace, readerPassIdentifier, passIdentifier,
                                    Set.of(HazardKind.WRITE_AFTER_READ), false);
                        }
                    }
                    readerPassIdentifiers.clear();
                    if (lastWriterPassIdentifier != null
                            && lastWriterPassIdentifier != passIdentifier) {
                        addDependency(workspace, lastWriterPassIdentifier, passIdentifier,
                                Set.of(HazardKind.WRITE_AFTER_WRITE), false);
                    }
                    lastWriterPassIdentifier = passIdentifier;
                }
            }
        }
        Set<String> livePassIdentifiers = new LinkedHashSet<>();
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            livePassIdentifiers.add(String.valueOf(plannedPass.getPassIdentifier()));
        }
        for (PassOrderConstraint orderConstraint
                : workspace.m_frozen_graph.getGraphDefinition().getOrderConstraints()) {
            if (livePassIdentifiers.contains(String.valueOf(orderConstraint.getBeforePassIdentifier()))
                    && livePassIdentifiers.contains(
                    String.valueOf(orderConstraint.getAfterPassIdentifier()))) {
                addDependency(workspace, orderConstraint.getBeforePassIdentifier(),
                        orderConstraint.getAfterPassIdentifier(), Set.of(), true);
            }
        }
    }

    private void scheduleLivePasses(GraphCompilationWorkspace workspace)
            throws GraphValidationException {
        Map<Long, Integer> incomingCounts = new LinkedHashMap<>();
        Map<Long, List<Long>> successors = new LinkedHashMap<>();
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            incomingCounts.put(plannedPass.getPassIdentifier(), 0);
            successors.put(plannedPass.getPassIdentifier(), new ArrayList<>());
        }
        for (PassDependency dependency : workspace.m_dependencies) {
            if (!incomingCounts.containsKey(dependency.getSourcePassIdentifier())
                    || !incomingCounts.containsKey(dependency.getDestinationPassIdentifier())) {
                continue;
            }
            incomingCounts.merge(dependency.getDestinationPassIdentifier(), 1, Integer::sum);
            successors.get(dependency.getSourcePassIdentifier())
                    .add(dependency.getDestinationPassIdentifier());
        }
        List<PlannedPass> orderedPasses = new ArrayList<>();
        List<Long> readyPassIdentifiers = new ArrayList<>();
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            if (incomingCounts.get(plannedPass.getPassIdentifier()) == 0) {
                readyPassIdentifiers.add(plannedPass.getPassIdentifier());
            }
        }
        int executionOrderIndex = 0;
        Map<Long, PreparedPass> preparedPassByPassIdentifier = new HashMap<>();
        for (PreparedPass preparedPass : workspace.m_frozen_graph.getPreparedPasses()) {
            preparedPassByPassIdentifier.put(preparedPass.getPassIdentifier(), preparedPass);
        }
        Map<Long, Integer> stableOrderByPassIdentifier = new HashMap<>();
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            stableOrderByPassIdentifier.put(plannedPass.getPassIdentifier(),
                    plannedPass.getStableOrderIndex());
        }
        while (!readyPassIdentifiers.isEmpty()) {
            readyPassIdentifiers.sort(java.util.Comparator.comparingLong(
                    passIdentifier -> stableOrderByPassIdentifier
                            .getOrDefault(passIdentifier, Integer.MAX_VALUE)));
            Long passIdentifier = readyPassIdentifiers.remove(0);
            orderedPasses.add(new PlannedPass(passIdentifier,
                    stableOrderByPassIdentifier.getOrDefault(passIdentifier, 0),
                    executionOrderIndex, detectExecutionDomain(workspace, passIdentifier),
                    preparedPassByPassIdentifier.get(passIdentifier),
                    List.copyOf(successorsOf(workspace, passIdentifier))));
            executionOrderIndex++;
            for (Long successorIdentifier : successors.get(passIdentifier)) {
                int remainingCount = incomingCounts.merge(successorIdentifier, -1, Integer::sum);
                if (remainingCount == 0) {
                    readyPassIdentifiers.add(successorIdentifier);
                }
            }
        }
        if (orderedPasses.size() != workspace.m_live_passes.size()) {
            throw failure(workspace, RenderingErrorCode.DEPENDENCY_CYCLE, 0L,
                    "scheduleLivePasses", "live pass graph contains a cycle");
        }
        workspace.m_live_passes.clear();
        workspace.m_live_passes.addAll(orderedPasses);
    }

    private PassExecutionDomain detectExecutionDomain(GraphCompilationWorkspace workspace,
                                                      long passIdentifier) {
        for (RenderPassNode passNode : workspace.m_frozen_graph.getGraphDefinition()
                .getPassNodes()) {
            if (passNode.getPassIdentifier() == passIdentifier) {
                return passNode.getExecutionDomain();
            }
        }
        return PassExecutionDomain.COMPUTE;
    }

    private List<Long> successorsOf(GraphCompilationWorkspace workspace, long passIdentifier) {
        List<Long> predecessors = new ArrayList<>();
        for (PassDependency dependency : workspace.m_dependencies) {
            if (dependency.getDestinationPassIdentifier() == passIdentifier) {
                predecessors.add(dependency.getSourcePassIdentifier());
            }
        }
        return predecessors;
    }

    private void buildSynchronizationRequirements(GraphCompilationWorkspace workspace) {
        for (PassDependency dependency : workspace.m_dependencies) {
            Set<HazardKind> hazardKinds = dependency.getHazardKinds();
            if (hazardKinds.isEmpty()) {
                continue;
            }
            for (PlannedResourceUse sourceUse : usesOf(workspace,
                    dependency.getSourcePassIdentifier())) {
                for (PlannedResourceUse destinationUse : usesOf(workspace,
                        dependency.getDestinationPassIdentifier())) {
                    if (!sourceUse.getResourceHandle()
                            .equals(destinationUse.getResourceHandle())
                            || !sourceUse.getRange().overlaps(destinationUse.getRange())) {
                        continue;
                    }
                    workspace.m_synchronization_requirements.add(
                            new SynchronizationRequirement(
                                    dependency.getSourcePassIdentifier(),
                                    dependency.getDestinationPassIdentifier(),
                                    sourceUse.getResourceHandle(),
                                    intersectionRange(sourceUse.getRange(),
                                            destinationUse.getRange()),
                                    sourceUse.getWriteUsages().isEmpty()
                                            ? sourceUse.getReadUsages()
                                            : sourceUse.getWriteUsages(),
                                    destinationUse.getReadUsages().isEmpty()
                                            ? destinationUse.getWriteUsages()
                                            : destinationUse.getReadUsages(),
                                    hazardKinds));
                }
            }
        }
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            for (PlannedResourceUse plannedUse : usesOf(workspace,
                    plannedPass.getPassIdentifier())) {
                workspace.m_first_use_index.merge(plannedUse.getResourceHandle(),
                        plannedPass.getExecutionOrderIndex(), Math::min);
                workspace.m_last_use_index.merge(plannedUse.getResourceHandle(),
                        plannedPass.getExecutionOrderIndex(), Math::max);
            }
        }
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            ResourceHandle outputHandle = outputDeclaration.getResourceReference()
                    .getResourceHandle();
            Integer lastUseIndex = workspace.m_last_use_index.get(outputHandle);
            if (lastUseIndex != null) {
                workspace.m_synchronization_requirements.add(new SynchronizationRequirement(
                        plannedPassIdentifierAt(workspace, lastUseIndex), 0L, outputHandle,
                        outputDeclaration.getResourceReference().getRange(),
                        Set.of(), Set.of(outputDeclaration.getFinalUsage()),
                        Set.of(HazardKind.OUTPUT_EXIT)));
            }
        }
    }

    private long plannedPassIdentifierAt(GraphCompilationWorkspace workspace,
                                         int executionOrderIndex) {
        for (PlannedPass plannedPass : workspace.m_live_passes) {
            if (plannedPass.getExecutionOrderIndex() == executionOrderIndex) {
                return plannedPass.getPassIdentifier();
            }
        }
        return 0L;
    }

    private List<PlannedResourceUse> usesOf(GraphCompilationWorkspace workspace,
                                            long passIdentifier) {
        List<PlannedResourceUse> uses = new ArrayList<>();
        for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
            if (plannedUse.getPassIdentifier() == passIdentifier) {
                uses.add(plannedUse);
            }
        }
        return uses;
    }

    private ResourceRange intersectionRange(ResourceRange leftRange, ResourceRange rightRange) {
        return leftRange.intersection(rightRange).orElse(leftRange);
    }

    private void buildResourceLifetimes(GraphCompilationWorkspace workspace) {
        LinkedHashSet<ResourceHandle> resourceHandles = new LinkedHashSet<>();
        resourceHandles.addAll(workspace.m_first_use_index.keySet());
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            resourceHandles.add(outputDeclaration.getResourceReference().getResourceHandle());
        }
        for (ResourceHandle resourceHandle : resourceHandles) {
            Integer firstUseIndex = workspace.m_first_use_index.get(resourceHandle);
            Integer lastUseIndex = workspace.m_last_use_index.get(resourceHandle);
            boolean isExported = isExported(workspace, resourceHandle);
            Set<ResourceUsage> requiredUsages = new LinkedHashSet<>();
            for (PlannedResourceUse plannedUse : workspace.m_resource_uses) {
                if (plannedUse.getResourceHandle().equals(resourceHandle)) {
                    requiredUsages.addAll(plannedUse.getReadUsages());
                    requiredUsages.addAll(plannedUse.getWriteUsages());
                }
            }
            boolean isExternallyOwned = false;
            try {
                isExternallyOwned = workspace.m_frozen_graph.getResourceSnapshot()
                        .getDescription(resourceHandle)
                        .getOwnership()
                        == BarriEww.Core.Rendering.Resources.ResourceOwnership.BORROWED;
            } catch (RenderingOperationException ignoredFailure) {
                isExternallyOwned = false;
            }
            workspace.m_resource_lifetimes.add(new ResourceLifetime(resourceHandle,
                    firstUseIndex == null ? -1 : firstUseIndex,
                    lastUseIndex == null ? -1 : lastUseIndex, requiredUsages, isExported,
                    isExternallyOwned));
        }
    }

    private boolean isExported(GraphCompilationWorkspace workspace,
                               ResourceHandle resourceHandle) {
        for (GraphOutputDeclaration outputDeclaration : workspace.m_output_declarations) {
            if (outputDeclaration.getResourceReference().getResourceHandle()
                    .equals(resourceHandle)) {
                return true;
            }
        }
        return false;
    }

    private void addDependency(GraphCompilationWorkspace workspace, long sourcePassIdentifier,
                               long destinationPassIdentifier, Set<HazardKind> hazardKinds,
                               boolean isExplicitOrder) {
        for (PassDependency dependency : workspace.m_dependencies) {
            if (dependency.getSourcePassIdentifier() == sourcePassIdentifier
                    && dependency.getDestinationPassIdentifier() == destinationPassIdentifier) {
                if (hazardKinds.isEmpty()) {
                    if (isExplicitOrder && !dependency.isExplicitOrder()) {
                        workspace.m_dependencies.set(workspace.m_dependencies.indexOf(dependency),
                                new PassDependency(sourcePassIdentifier,
                                        destinationPassIdentifier, dependency.getHazardKinds(),
                                        true));
                    }
                    return;
                }
                if (dependency.getHazardKinds().containsAll(hazardKinds)) {
                    return;
                }
                Set<HazardKind> mergedHazardKinds =
                        new LinkedHashSet<>(dependency.getHazardKinds());
                mergedHazardKinds.addAll(hazardKinds);
                workspace.m_dependencies.set(workspace.m_dependencies.indexOf(dependency),
                        new PassDependency(sourcePassIdentifier, destinationPassIdentifier,
                                mergedHazardKinds,
                                dependency.isExplicitOrder() || isExplicitOrder));
                return;
            }
        }
        workspace.m_dependencies.add(new PassDependency(sourcePassIdentifier,
                destinationPassIdentifier, hazardKinds, isExplicitOrder));
    }

    private GraphValidationException failure(GraphCompilationWorkspace workspace,
                                             RenderingErrorCode errorCode, long passIdentifier,
                                             String operationName, String detail) {
        return new GraphValidationException(new RenderingFailure(errorCode,
                workspace.m_frozen_graph.getExecutionIdentity(), passIdentifier, null,
                operationName, detail, null));
    }
}
