package BarriEww.Core.Rendering.Graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * Immutable figure definition: passes, resource collections, both relation kinds, outputs and the
 * explicit upload producer. Structural changes replace this value and its revision instead of
 * mutating a definition that is being prepared.
 */
public final class GraphDefinition {
    private final long m_graph_identifier;
    private final long m_definition_revision;
    private final List<RenderPassNode> m_pass_nodes;
    private final List<ResourceNode> m_resource_nodes;
    private final List<PreparationDependency> m_preparation_dependencies;
    private final List<PassOrderConstraint> m_order_constraints;
    private final List<GraphOutputDeclaration> m_output_declarations;
    private final long m_upload_pass_identifier;

    /**
     * @param long graphIdentifier Stable graph identity; positive
     * @param long definitionRevision Definition revision; positive
     * @param List<RenderPassNode> passNodes Passes in stable default order
     * @param List<ResourceNode> resourceNodes Resource collections owned by providers
     * @param List<PreparationDependency> preparationDependencies Prepare-only ordering
     * @param List<PassOrderConstraint> orderConstraints Live-pass ordering
     * @param List<GraphOutputDeclaration> outputDeclarations Definition-level outputs
     * @param long uploadPassIdentifier Explicit upload producer; zero means the graph accepts no
     *        uploads
     * @throws IllegalArgumentException When identities repeat, a relation names an unknown pass, a
     *         relation list contains a cycle, an output name repeats, or the declared upload pass
     *         is not the first TRANSFER pass
     */
    public GraphDefinition(long graphIdentifier, long definitionRevision,
                           List<RenderPassNode> passNodes, List<ResourceNode> resourceNodes,
                           List<PreparationDependency> preparationDependencies,
                           List<PassOrderConstraint> orderConstraints,
                           List<GraphOutputDeclaration> outputDeclarations,
                           long uploadPassIdentifier) {
        if (graphIdentifier <= 0L || definitionRevision <= 0L) {
            throw new IllegalArgumentException("Graph identity and revision must be positive");
        }
        if (uploadPassIdentifier < 0L) {
            throw new IllegalArgumentException(
                    "uploadPassIdentifier must not be negative: " + uploadPassIdentifier);
        }
        List<RenderPassNode> copiedPasses = List.copyOf(
                Objects.requireNonNull(passNodes, "passNodes"));
        List<ResourceNode> copiedResourceNodes = List.copyOf(
                Objects.requireNonNull(resourceNodes, "resourceNodes"));
        Set<Long> passIdentifiers = new HashSet<>();
        for (RenderPassNode passNode : copiedPasses) {
            if (!passIdentifiers.add(passNode.getPassIdentifier())) {
                throw new IllegalArgumentException(
                        "Duplicate pass identifier: " + passNode.getPassIdentifier());
            }
        }
        Set<Long> resourceNodeIdentifiers = new HashSet<>();
        for (ResourceNode resourceNode : copiedResourceNodes) {
            if (!resourceNodeIdentifiers.add(resourceNode.getResourceNodeIdentifier())) {
                throw new IllegalArgumentException(
                        "Duplicate resource node identifier: "
                                + resourceNode.getResourceNodeIdentifier());
            }
            if (resourceNode.getProviderPassIdentifier() != 0L
                    && !passIdentifiers.contains(resourceNode.getProviderPassIdentifier())) {
                throw new IllegalArgumentException("Resource node provider is unknown: "
                        + resourceNode.getProviderPassIdentifier());
            }
        }
        List<PreparationDependency> copiedPreparationDependencies = List.copyOf(
                Objects.requireNonNull(preparationDependencies, "preparationDependencies"));
        for (PreparationDependency preparationDependency : copiedPreparationDependencies) {
            requireKnownPass(passIdentifiers, preparationDependency.getBeforePassIdentifier());
            requireKnownPass(passIdentifiers, preparationDependency.getAfterPassIdentifier());
        }
        List<PassOrderConstraint> copiedOrderConstraints = List.copyOf(
                Objects.requireNonNull(orderConstraints, "orderConstraints"));
        for (PassOrderConstraint orderConstraint : copiedOrderConstraints) {
            requireKnownPass(passIdentifiers, orderConstraint.getBeforePassIdentifier());
            requireKnownPass(passIdentifiers, orderConstraint.getAfterPassIdentifier());
        }
        requireAcyclicPreparation(copiedPreparationDependencies);
        requireAcyclicOrder(copiedOrderConstraints);
        List<GraphOutputDeclaration> copiedOutputDeclarations = List.copyOf(
                Objects.requireNonNull(outputDeclarations, "outputDeclarations"));
        Set<String> outputNames = new HashSet<>();
        for (GraphOutputDeclaration outputDeclaration : copiedOutputDeclarations) {
            if (!outputNames.add(outputDeclaration.getOutputName())) {
                throw new IllegalArgumentException(
                        "Duplicate output name: " + outputDeclaration.getOutputName());
            }
        }
        if (uploadPassIdentifier > 0L) {
            RenderPassNode firstPass = copiedPasses.isEmpty() ? null : copiedPasses.get(0);
            if (firstPass == null
                    || firstPass.getPassIdentifier() != uploadPassIdentifier) {
                throw new IllegalArgumentException(
                        "The upload producer must be the first pass of the definition");
            }
            if (firstPass.getExecutionDomain() != PassExecutionDomain.TRANSFER) {
                throw new IllegalArgumentException(
                        "The upload producer must run in the transfer domain");
            }
        }
        m_graph_identifier = graphIdentifier;
        m_definition_revision = definitionRevision;
        m_pass_nodes = copiedPasses;
        m_resource_nodes = copiedResourceNodes;
        m_preparation_dependencies = copiedPreparationDependencies;
        m_order_constraints = copiedOrderConstraints;
        m_output_declarations = copiedOutputDeclarations;
        m_upload_pass_identifier = uploadPassIdentifier;
    }

    /**
     * @return long Stable graph identity
     */
    public long getGraphIdentifier() {
        return m_graph_identifier;
    }

    /**
     * @return long Definition revision
     */
    public long getDefinitionRevision() {
        return m_definition_revision;
    }

    /**
     * @return List<RenderPassNode> Immutable passes in default order
     */
    public List<RenderPassNode> getPassNodes() {
        return m_pass_nodes;
    }

    /**
     * @return List<ResourceNode> Immutable resource collections
     */
    public List<ResourceNode> getResourceNodes() {
        return m_resource_nodes;
    }

    /**
     * @return List<PreparationDependency> Immutable prepare-only relations
     */
    public List<PreparationDependency> getPreparationDependencies() {
        return m_preparation_dependencies;
    }

    /**
     * @return List<PassOrderConstraint> Immutable live-pass relations
     */
    public List<PassOrderConstraint> getOrderConstraints() {
        return m_order_constraints;
    }

    /**
     * @return List<GraphOutputDeclaration> Immutable definition-level outputs
     */
    public List<GraphOutputDeclaration> getOutputDeclarations() {
        return m_output_declarations;
    }

    /**
     * @return long Explicit upload producer identity, or zero
     */
    public long getUploadPassIdentifier() {
        return m_upload_pass_identifier;
    }

    private static void requireKnownPass(Set<Long> passIdentifiers, long passIdentifier) {
        if (!passIdentifiers.contains(passIdentifier)) {
            throw new IllegalArgumentException(
                    "Relation names an unknown pass: " + passIdentifier);
        }
    }

    private static void requireAcyclicPreparation(
            List<PreparationDependency> preparationDependencies) {
        Map<Long, List<Long>> successors = new HashMap<>();
        for (PreparationDependency preparationDependency : preparationDependencies) {
            successors.computeIfAbsent(preparationDependency.getBeforePassIdentifier(),
                    ignoredKey -> new ArrayList<>())
                    .add(preparationDependency.getAfterPassIdentifier());
        }
        requireAcyclic(successors);
    }

    private static void requireAcyclicOrder(List<PassOrderConstraint> orderConstraints) {
        Map<Long, List<Long>> successors = new HashMap<>();
        for (PassOrderConstraint orderConstraint : orderConstraints) {
            successors.computeIfAbsent(orderConstraint.getBeforePassIdentifier(),
                    ignoredKey -> new ArrayList<>())
                    .add(orderConstraint.getAfterPassIdentifier());
        }
        requireAcyclic(successors);
    }

    private static void requireAcyclic(Map<Long, List<Long>> successors) {
        Map<Long, Integer> visitStates = new HashMap<>();
        for (Long candidateIdentifier : successors.keySet()) {
            requireAcyclicFrom(candidateIdentifier, successors, visitStates);
        }
    }

    private static void requireAcyclicFrom(Long passIdentifier, Map<Long, List<Long>> successors,
                                           Map<Long, Integer> visitStates) {
        Integer visitState = visitStates.get(passIdentifier);
        if (visitState != null && visitState == 2) {
            return;
        }
        if (visitState != null && visitState == 1) {
            throw new IllegalArgumentException(
                    "Relation cycle detected at pass " + passIdentifier);
        }
        visitStates.put(passIdentifier, 1);
        Deque<Long> pendingIdentifiers = new ArrayDeque<>(
                successors.getOrDefault(passIdentifier, List.of()));
        while (!pendingIdentifiers.isEmpty()) {
            Long nextIdentifier = pendingIdentifiers.removeFirst();
            Integer nextState = visitStates.get(nextIdentifier);
            if (nextState != null && nextState == 1) {
                throw new IllegalArgumentException(
                        "Relation cycle detected at pass " + nextIdentifier);
            }
            if (nextState == null) {
                visitStates.put(nextIdentifier, 1);
                pendingIdentifiers.addAll(successors.getOrDefault(nextIdentifier, List.of()));
            }
        }
        visitStates.put(passIdentifier, 2);
    }
}
