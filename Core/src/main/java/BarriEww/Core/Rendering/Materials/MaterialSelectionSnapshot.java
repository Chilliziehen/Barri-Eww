package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value published to one execution; safe to read from preparation and
 * task building.
 * All material selections of one pass. Every selection keeps its exact material and shader version,
 * so task building never reads the material system again.
 */
public final class MaterialSelectionSnapshot {
    private static final Comparator<MaterialSelectionKey> m_selection_key_comparator =
            Comparator.comparingLong(MaterialSelectionKey::getObjectIdentifier)
                    .thenComparingInt(MaterialSelectionKey::getMaterialSlotIndex)
                    .thenComparing(MaterialSelectionKey::getPurpose);

    private final ExecutionIdentity m_execution_identity;
    private final Map<MaterialSelectionKey, MaterialSelection> m_selections;

    /**
     * @param ExecutionIdentity executionIdentity Execution these selections belong to
     * @param Map<MaterialSelectionKey, MaterialSelection> selections Selection per key
     * @throws IllegalArgumentException When a key purpose differs from its selection purpose or a
     *         selection identity repeats
     */
    public MaterialSelectionSnapshot(ExecutionIdentity executionIdentity,
                                     Map<MaterialSelectionKey, MaterialSelection> selections) {
        m_execution_identity = Objects.requireNonNull(executionIdentity, "executionIdentity");
        Map<MaterialSelectionKey, MaterialSelection> copiedSelections = Map.copyOf(
                Objects.requireNonNull(selections, "selections"));
        List<Long> observedIdentifiers = new ArrayList<>();
        for (Map.Entry<MaterialSelectionKey, MaterialSelection> selectionEntry
                : copiedSelections.entrySet()) {
            if (selectionEntry.getKey().getPurpose() != selectionEntry.getValue().getPurpose()) {
                throw new IllegalArgumentException(
                        "Selection key purpose differs from the selection purpose");
            }
            long selectionIdentifier = selectionEntry.getValue().getSelectionIdentifier();
            if (observedIdentifiers.contains(selectionIdentifier)) {
                throw new IllegalArgumentException(
                        "Duplicate selection identifier: " + selectionIdentifier);
            }
            observedIdentifiers.add(selectionIdentifier);
        }
        m_selections = new LinkedHashMap<>(copiedSelections);
    }

    /**
     * @return ExecutionIdentity Execution these selections belong to
     */
    public ExecutionIdentity getExecutionIdentity() {
        return m_execution_identity;
    }

    /**
     * @param MaterialSelectionKey selectionKey Exact key to resolve
     * @return MaterialSelection Selection of that key
     * @throws RenderingOperationException When no selection uses that key
     */
    public MaterialSelection getSelection(MaterialSelectionKey selectionKey)
            throws RenderingOperationException {
        MaterialSelection selection = m_selections.get(selectionKey);
        if (selection == null) {
            throw new RenderingOperationException(new RenderingFailure(
                    RenderingErrorCode.STALE_HANDLE, m_execution_identity, 0L, null,
                    "getSelection", "no selection uses " + selectionKey, null));
        }
        return selection;
    }

    /**
     * @return List<MaterialSelection> Selections sorted by object, slot and purpose
     */
    public List<MaterialSelection> getSelections() {
        List<MaterialSelectionKey> sortedKeys = new ArrayList<>(m_selections.keySet());
        sortedKeys.sort(m_selection_key_comparator);
        List<MaterialSelection> sortedSelections = new ArrayList<>(sortedKeys.size());
        for (MaterialSelectionKey selectionKey : sortedKeys) {
            sortedSelections.add(m_selections.get(selectionKey));
        }
        return List.copyOf(sortedSelections);
    }

    /**
     * @return List<ResourceAccess> Every declared access, deduplicated by exact equality only
     */
    public List<ResourceAccess> getAccessDeclarations() {
        List<ResourceAccess> aggregatedAccesses = new ArrayList<>();
        for (MaterialSelection selection : getSelections()) {
            for (ResourceAccess access : selection.getAccessDeclarations()) {
                boolean isAlreadyPresent = aggregatedAccesses.stream()
                        .anyMatch(existingAccess -> isSameAccess(existingAccess, access));
                if (!isAlreadyPresent) {
                    aggregatedAccesses.add(access);
                }
            }
        }
        return List.copyOf(aggregatedAccesses);
    }

    private static boolean isSameAccess(ResourceAccess leftAccess, ResourceAccess rightAccess) {
        return leftAccess.getResourceReference().equals(rightAccess.getResourceReference())
                && leftAccess.getAccessMode() == rightAccess.getAccessMode()
                && leftAccess.getUsage() == rightAccess.getUsage()
                && leftAccess.getInitializationAction() == rightAccess.getInitializationAction()
                && leftAccess.getWriteCoverage() == rightAccess.getWriteCoverage()
                && leftAccess.getStorePolicy() == rightAccess.getStorePolicy()
                && leftAccess.getSourceDescription().equals(rightAccess.getSourceDescription());
    }
}
