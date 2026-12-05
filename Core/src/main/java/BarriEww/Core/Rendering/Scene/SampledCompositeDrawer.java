package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.CommandStream.CommandStreamBindPoint;
import BarriEww.Core.CommandStream.CommandStreamFormat;
import BarriEww.Core.CommandStream.CommandStreamOpcode;
import BarriEww.Core.CommandStream.CommandStreamWriter;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.PreparedRenderingScope;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance serves one execution on the coordination thread.
 * Drawer of the sampled composite pass: it turns one full-screen sampled draw into a single
 * GRAPHICS task. The command stream binds the batch's pipeline and binding slots, sets the viewport
 * and scissor to the pass extent and draws the three-vertex full-screen triangle; the material's
 * fragment shader decides what the sampled image becomes on the way to the colour attachment.
 */
public final class SampledCompositeDrawer {
    /** Lane header the reference writer always prepends; it belongs to the BECS 0.1 module format. */
    private static final long m_lane_header_byte_size =
            CommandStreamFormat.m_stream_header_byte_size;
    /** Pipeline bind (16), binding bind (24), viewport (32), scissor (24), draw (24). */
    public static final long m_command_stream_byte_size = 16L + 24L + 32L + 24L + 24L;
    /** Vertices of the full-screen triangle the built-in vertex shader generates by vertex pulling. */
    public static final int m_fullscreen_triangle_vertex_count = 3;

    private final int m_pipeline_slot_index;
    private final int m_binding_slot_index;
    private final int m_draw_width;
    private final int m_draw_height;

    /**
     * @param int pipelineSlotIndex Index into the batch's pipeline slots
     * @param int bindingSlotIndex Index into the batch's binding slots
     * @param int drawWidth Drawn width in texels
     * @param int drawHeight Drawn height in texels
     * @throws IllegalArgumentException When a slot index or the extent is invalid
     */
    public SampledCompositeDrawer(int pipelineSlotIndex, int bindingSlotIndex, int drawWidth,
                                  int drawHeight) {
        if (pipelineSlotIndex < 0 || bindingSlotIndex < 0) {
            throw new IllegalArgumentException("sampled draw needs non-negative slot indices");
        }
        if (drawWidth <= 0 || drawHeight <= 0) {
            throw new IllegalArgumentException("sampled draw extent must be positive");
        }
        m_pipeline_slot_index = pipelineSlotIndex;
        m_binding_slot_index = bindingSlotIndex;
        m_draw_width = drawWidth;
        m_draw_height = drawHeight;
    }

    /**
     * @return int Index into the batch's pipeline slots
     */
    public int getPipelineSlotIndex() {
        return m_pipeline_slot_index;
    }

    /**
     * @return int Index into the batch's binding slots
     */
    public int getBindingSlotIndex() {
        return m_binding_slot_index;
    }

    /**
     * @note ThreadSafety: Coordination thread, during task building.
     * Appends one GRAPHICS task inside the pass's single rendering scope. Both images must already
     * own a frozen use of this pass, otherwise the batch would claim work the plan never granted.
     *
     * @param FramePlan framePlan Frozen plan of this execution
     * @param long passIdentifier Sampled composite pass
     * @param long batchIdentifier Submission batch that carries the task
     * @param long executionOrderKey Stable order key of the task
     * @param List<Long> recordingDependencyIdentifiers Tasks that must be recorded first
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @return long Identity of the appended task
     * @throws RenderingOperationException When the pass owns no single scope, a use is missing or
     *         the builder rejects the task
     */
    public long appendSampledTask(FramePlan framePlan, long passIdentifier, long batchIdentifier,
                                  long executionOrderKey,
                                  List<Long> recordingDependencyIdentifiers,
                                  RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(taskBuilder, "taskBuilder");
        Objects.requireNonNull(recordingDependencyIdentifiers, "recordingDependencyIdentifiers");
        final List<Integer> useIndices = usesOfPass(framePlan, passIdentifier);
        if (useIndices.size() < 2) {
            throw failure(passIdentifier,
                "sampled composite pass must own a read and a write use of its two images");
        }
        final List<PreparedRenderingScope> scopes =
                framePlan.getPass(passIdentifier).getPreparedPass().getRenderingScopes();
        if (scopes.size() != 1) {
            throw failure(passIdentifier,
                "sampled composite pass must own exactly one rendering scope");
        }
        final byte[] commandStreamBytes = buildCommandStream();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment streamSegment =
                arena.allocate(commandStreamBytes.length, 8L);
            MemorySegment.copy(commandStreamBytes, 0, streamSegment, ValueLayout.JAVA_BYTE, 0L,
                commandStreamBytes.length);
            return taskBuilder.appendTask(batchIdentifier, RenderTaskKind.GRAPHICS,
                executionOrderKey, scopes.get(0).getScopeIdentifier(), streamSegment, useIndices,
                recordingDependencyIdentifiers);
        }
    }

    /**
     * @return byte[] Bare command sequence of the draw, as the runtime parses it
     */
    byte[] buildCommandStream() {
        final byte[] streamBytes = new byte[(int) m_command_stream_byte_size];
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment target =
                    arena.allocate(m_lane_header_byte_size + m_command_stream_byte_size, 8L);
            final CommandStreamWriter writer = new CommandStreamWriter(target, 0, 0L);
            /* The pipeline bind comes first: the runtime binds descriptor sets against the layout
               of the pipeline that is bound. */
            writer.appendBindGraphicsPipeline(m_pipeline_slot_index);
            writer.appendBindResourceBindings(m_binding_slot_index,
                CommandStreamBindPoint.m_graphics, 0, new int[0]);
            writer.appendSetViewport(0f, 0f, (float) m_draw_width, (float) m_draw_height, 0f, 1f);
            writer.appendSetScissor(0, 0, m_draw_width, m_draw_height);
            writer.appendDraw(m_fullscreen_triangle_vertex_count, 1, 0, 0);
            writer.finish();
            MemorySegment.copy(target, ValueLayout.JAVA_BYTE, m_lane_header_byte_size, streamBytes,
                    0, (int) m_command_stream_byte_size);
        }
        return streamBytes;
    }

    /**
     * @return String Name of the operation code this drawer emits, for diagnostics
     */
    public String getOpcodeName() {
        return CommandStreamOpcode.DRAW.name();
    }

    private static List<Integer> usesOfPass(FramePlan framePlan, long passIdentifier) {
        final List<Integer> useIndices = new ArrayList<>();
        final List<PlannedResourceUse> uses = framePlan.getResourceUses();
        for (int useIndex = 0; useIndex < uses.size(); useIndex++) {
            if (uses.get(useIndex).getPassIdentifier() == passIdentifier) {
                useIndices.add(useIndex);
            }
        }
        return List.copyOf(useIndices);
    }

    private static RenderingOperationException failure(long passIdentifier, String detail) {
        return new RenderingOperationException(new RenderingFailure(
            RenderingErrorCode.UNDECLARED_ACCESS, null, passIdentifier, null, "sampledDrawer",
            detail, null));
    }
}
