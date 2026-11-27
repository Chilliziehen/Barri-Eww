package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Execution.PreparePassContext;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.ResolvedPassContext;
import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance belongs to one execution and one graph pass; created by the graph
 * factory on the coordination thread and never shared between executions.
 * Typed composite producer: one pass copies a source image into the presentation image so the host
 * frame keeps showing its own content. The copy is expressed as a COPY task carrying a CopyImage
 * command stream, because the graph's load policies can only clear or keep an attachment.
 */
public final class CopyPassHelper implements PassExecutionHelper {
    /** Stable helper type identifier. */
    public static final String m_helper_type_identifier = "builtin.copy.v1";
    /** Implementation revision of this helper. */
    public static final long m_implementation_revision = 1L;

    private final long m_pass_identifier;
    private final ResourceHandle m_source;
    private final ResourceRange m_source_range;
    private final ResourceHandle m_destination;
    private final ResourceRange m_destination_range;
    private final CopyDrawer m_drawer;
    private final int m_source_slot_index;
    private final int m_destination_slot_index;

    /**
     * @param long passIdentifier Identity of the pass this helper prepares
     * @param CopyDrawer drawer Drawer that carries the copy contract
     * @param ResourceHandle source Image copied from
     * @param ResourceRange sourceRange Range read from that image
     * @param ResourceHandle destination Image copied into
     * @param ResourceRange destinationRange Range written in that image
     * @throws IllegalArgumentException When an argument is missing
     */
    public CopyPassHelper(long passIdentifier, CopyDrawer drawer, ResourceHandle source,
                          ResourceRange sourceRange, ResourceHandle destination,
                          ResourceRange destinationRange) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException("passIdentifier must be positive");
        }
        m_pass_identifier = passIdentifier;
        m_drawer = Objects.requireNonNull(drawer, "drawer");
        m_source = Objects.requireNonNull(source, "source");
        m_source_range = Objects.requireNonNull(sourceRange, "sourceRange");
        m_destination = Objects.requireNonNull(destination, "destination");
        m_destination_range = Objects.requireNonNull(destinationRange, "destinationRange");
        m_source_slot_index = drawer.getSourceSlotIndex();
        m_destination_slot_index = drawer.getDestinationSlotIndex();
    }

    /**
     * @note ThreadSafety: Coordination thread, inside this pass's editor.
     * The definition already declares the read and the write, so preparation only has to confirm it
     * is preparing its own pass; there is no attachment scope to add.
     *
     * @param PreparePassContext context Context of this pass
     * @throws RenderingOperationException When the pass identity differs
     */
    @Override
    public void prepare(PreparePassContext context) throws RenderingOperationException {
        Objects.requireNonNull(context, "context");
        if (context.getPassIdentifier() != m_pass_identifier) {
            throw failure("prepare", "prepared pass differs from the helper's pass");
        }
    }

    /**
     * @note ThreadSafety: Coordination thread, during task building.
     * Publishes one batch carrying a single COPY task for this pass.
     *
     * @param ResolvedPassContext context Resolved plan and resources of this execution
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @throws RenderingOperationException When the batch or the task is rejected
     */
    @Override
    public void buildTasks(ResolvedPassContext context, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(taskBuilder, "taskBuilder");
        final PlannedPass plannedPass = context.getPlannedPass();
        final long batchIdentifier = taskBuilder.beginSubmissionBatch(m_pass_identifier,
            plannedPass.getStableOrderIndex(), List.of());
        m_drawer.appendCopyTask(context.getFramePlan(), m_pass_identifier, batchIdentifier,
            plannedPass.getStableOrderIndex(), List.of(), taskBuilder);
    }

    @Override
    public String getHelperTypeIdentifier() {
        return m_helper_type_identifier;
    }

    @Override
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    /**
     * @return long Identity of the pass this helper prepares
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    /**
     * @return ResourceHandle Image copied from
     */
    public ResourceHandle getSource() {
        return m_source;
    }

    /**
     * @return ResourceHandle Image copied into
     */
    public ResourceHandle getDestination() {
        return m_destination;
    }

    /**
     * @return ResourceRange Range read from the source
     */
    public ResourceRange getSourceRange() {
        return m_source_range;
    }

    /**
     * @return ResourceRange Range written in the destination
     */
    public ResourceRange getDestinationRange() {
        return m_destination_range;
    }

    /**
     * @return int Image table slot copied from
     */
    public int getSourceSlotIndex() {
        return m_source_slot_index;
    }

    /**
     * @return int Image table slot copied into
     */
    public int getDestinationSlotIndex() {
        return m_destination_slot_index;
    }

    /**
     * @note ThreadSafety: Coordination thread; pure check over an immutable snapshot.
     * The copy helper publishes no drawer configuration, so any configuration presented to it
     * belongs to another helper and is rejected instead of being silently accepted.
     *
     * @param PreparedDrawerConfiguration configuration Configuration offered to this helper
     * @throws IllegalStateException Always, because no configuration belongs to this helper
     */
    @Override
    public void validatePreparedConfiguration(
            BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        throw new IllegalStateException(
            "copy helper publishes no drawer configuration, received "
                + configuration.getDrawerTypeIdentifier());
    }

    private static RenderingOperationException failure(String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(
            RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, operationName, detail, null));
    }
}
