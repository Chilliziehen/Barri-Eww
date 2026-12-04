package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.CommandStream.CommandStreamFormat;
import BarriEww.Core.CommandStream.CommandStreamImageAspect;
import BarriEww.Core.CommandStream.CommandStreamImageLayout;
import BarriEww.Core.CommandStream.CommandStreamOpcode;
import BarriEww.Core.CommandStream.CommandStreamWriter;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.RenderTaskKind;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance serves one execution on the coordination thread.
 * Drawer of the composite pass: it turns one whole-image copy contract into a single COPY task that
 * carries a CopyImage command stream. It never fabricates uploads or draws.
 */
public final class CopyDrawer {
    /** Lane header the reference writer always prepends; it belongs to the BECS 0.1 module format. */
    private static final long m_lane_header_byte_size =
            CommandStreamFormat.m_stream_header_byte_size;
    /** One CopyImage command as the runtime's command interpreter reads it: no lane header. */
    public static final long m_command_stream_byte_size = 64L;

    private final int m_source_slot_index;
    private final int m_destination_slot_index;
    private final int m_copy_width;
    private final int m_copy_height;

    /**
     * @param int sourceSlotIndex Image table slot of the copied-from image
     * @param int destinationSlotIndex Image table slot of the copied-into image
     * @param int copyWidth Copied width in texels
     * @param int copyHeight Copied height in texels
     * @throws IllegalArgumentException When a slot, the extent or their combination is invalid
     */
    public CopyDrawer(int sourceSlotIndex, int destinationSlotIndex, int copyWidth,
                      int copyHeight) {
        if (sourceSlotIndex < 0 || destinationSlotIndex < 0
            || sourceSlotIndex == destinationSlotIndex) {
            throw new IllegalArgumentException(
                "copy needs two distinct non-negative slot indices");
        }
        if (copyWidth <= 0 || copyHeight <= 0) {
            throw new IllegalArgumentException("copy extent must be positive");
        }
        m_source_slot_index = sourceSlotIndex;
        m_destination_slot_index = destinationSlotIndex;
        m_copy_width = copyWidth;
        m_copy_height = copyHeight;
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
     * @note ThreadSafety: Coordination thread, during task building.
     * Appends one COPY task carrying the CopyImage command. Both handles must already own a frozen
     * use of this pass, otherwise the batch would claim work the plan never granted.
     *
     * @param FramePlan framePlan Frozen plan of this execution
     * @param long passIdentifier Composite pass
     * @param long batchIdentifier Submission batch that carries the task
     * @param long executionOrderKey Stable order key of the task
     * @param List<Long> recordingDependencyIdentifiers Tasks that must be recorded first
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @return long Identity of the appended task
     * @throws RenderingOperationException When a use is missing or the builder rejects the task
     */
    public long appendCopyTask(FramePlan framePlan, long passIdentifier, long batchIdentifier,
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
                "composite pass must own a read and a write use of its two images");
        }
        final byte[] commandStreamBytes = buildCommandStream();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment streamSegment =
                arena.allocate(commandStreamBytes.length, 8L);
            MemorySegment.copy(commandStreamBytes, 0, streamSegment, ValueLayout.JAVA_BYTE, 0L,
                commandStreamBytes.length);
            return taskBuilder.appendTask(batchIdentifier, RenderTaskKind.COPY, executionOrderKey,
                0L, streamSegment, useIndices, recordingDependencyIdentifiers);
        }
    }

    /**
     * @return byte[] Finished command stream carrying one CopyImage command. A task stream is the
     *         bare command sequence the 0.2 runtime parses; the writer's lane header stays out of
     *         it, otherwise the runtime would read the header as a command and reject the task.
     */
    byte[] buildCommandStream() {
        final byte[] streamBytes = new byte[(int) m_command_stream_byte_size];
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment target =
                    arena.allocate(m_lane_header_byte_size + m_command_stream_byte_size, 8L);
            final CommandStreamWriter writer = new CommandStreamWriter(target, 0, 0L);
            writer.appendCopyImage(m_source_slot_index, m_destination_slot_index,
                CommandStreamImageLayout.COLOR_ATTACHMENT,
                CommandStreamImageLayout.TRANSFER_DESTINATION,
                CommandStreamImageAspect.m_color, 0, 0, 0, 0, 1, m_copy_width, m_copy_height, 1);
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
        return CommandStreamOpcode.COPY_IMAGE.name();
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
            RenderingErrorCode.UNDECLARED_ACCESS, null, passIdentifier, null, "copyDrawer", detail,
            null));
    }
}
