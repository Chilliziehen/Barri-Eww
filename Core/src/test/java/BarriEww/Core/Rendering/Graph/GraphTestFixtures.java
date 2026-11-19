package BarriEww.Core.Rendering.Graph;

import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import java.util.List;
import java.util.Map;

/**
 * @note ThreadSafety: Test-only factory; creates immutable fixtures on the calling thread.
 * Builds graph values whose constructors are package-private so other packages can test against
 * them without widening production visibility.
 */
public final class GraphTestFixtures {

    private GraphTestFixtures() {
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution the pass belongs to
     * @param long passIdentifier Pass identity
     * @return PreparedPass Prepared pass with an empty description
     */
    public static PreparedPass createPreparedPass(ExecutionIdentity executionIdentity,
                                                  long passIdentifier) {
        return new PreparedPass(passIdentifier, 1L, true,
                new RenderingDescription(List.of(), List.of(), null, null),
                new MaterialSelectionSnapshot(executionIdentity, Map.of()), List.of(), 0L,
                List.of(), List.of());
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution the plan belongs to
     * @param PreparedPass preparedPass Single live pass
     * @param long passIdentifier Pass identity
     * @return FramePlan Plan with one pass and no resources
     */
    public static FramePlan createPlan(ExecutionIdentity executionIdentity,
                                       PreparedPass preparedPass, long passIdentifier) {
        return new FramePlan(executionIdentity,
                List.of(new PlannedPass(passIdentifier, 0, 0, PassExecutionDomain.GRAPHICS,
                        preparedPass, List.of())),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    /**
     * @param ExecutionIdentity executionIdentity Execution the graph belongs to
     * @param GraphDefinition definition Definition the graph selects
     * @param PreparedPass preparedPass Prepared pass of that definition
     * @param LogicalResourceSnapshot resourceSnapshot Snapshot of the same execution
     * @return FrozenGraph Frozen graph with one prepared pass
     * @throws GraphValidationException When the snapshot or scopes are invalid
     */
    public static FrozenGraph createFrozenGraph(ExecutionIdentity executionIdentity,
                                                GraphDefinition definition,
                                                PreparedPass preparedPass,
                                                LogicalResourceSnapshot resourceSnapshot)
            throws GraphValidationException {
        return new FrozenGraph(executionIdentity, definition, List.of(preparedPass), List.of(),
                resourceSnapshot, 1L);
    }
}
