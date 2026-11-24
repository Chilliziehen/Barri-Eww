package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless except for the fixed chunk size; one instance can serve one
 * execution and is only called from the coordination thread.
 * Drawer of the explicit upload producer. It turns the sealed upload list into deterministic UPLOAD
 * tasks: identities stay in their declared order, each task carries only the resource-use indices
 * that the frozen plan granted to this pass, and no command stream is fabricated.
 */
public final class UploadDrawer {
    private final int m_maximum_uploads_per_task;

    /**
     * @param int maximumUploadsPerTask Positive chunk size
     * @throws IllegalArgumentException When the chunk size is not positive
     */
    public UploadDrawer(int maximumUploadsPerTask) {
        if (maximumUploadsPerTask <= 0) {
            throw new IllegalArgumentException(
                    "maximumUploadsPerTask must be positive: " + maximumUploadsPerTask);
        }
        m_maximum_uploads_per_task = maximumUploadsPerTask;
    }

    /**
     * @return int Positive chunk size of one UPLOAD task
     */
    public int getMaximumUploadsPerTask() {
        return m_maximum_uploads_per_task;
    }

    /**
     * @note ThreadSafety: Coordination thread, during task building.
     * Appends UPLOAD tasks for the sealed uploads of one pass. Every upload must already have a
     * frozen write use of this pass, otherwise the batch would claim work the plan never granted.
     *
     * @param FramePlan framePlan Frozen plan of this execution
     * @param long passIdentifier Upload producer pass
     * @param List<ResourceUpload> uploads Sealed uploads in declared order
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @param long batchIdentifier Submission batch that carries the tasks
     * @param long firstExecutionOrderKey Execution order key of the first chunk
     * @param List<Long> recordingDependencyIdentifiers Tasks that must be recorded first
     * @return int Number of appended UPLOAD tasks
     * @throws RenderingOperationException When an upload has no frozen write use or the builder
     *         rejects the task
     */
    public int appendUploadTasks(FramePlan framePlan, long passIdentifier,
                                 List<ResourceUpload> uploads, RenderTaskBuilder taskBuilder,
                                 long batchIdentifier, long firstExecutionOrderKey,
                                 List<Long> recordingDependencyIdentifiers)
            throws RenderingOperationException {
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(uploads, "uploads");
        Objects.requireNonNull(taskBuilder, "taskBuilder");
        Objects.requireNonNull(recordingDependencyIdentifiers, "recordingDependencyIdentifiers");
        if (uploads.isEmpty()) {
            return 0;
        }
        int appendedTaskCount = 0;
        long executionOrderKey = firstExecutionOrderKey;
        for (int chunkStart = 0; chunkStart < uploads.size();
                chunkStart += m_maximum_uploads_per_task) {
            int chunkEnd = Math.min(chunkStart + m_maximum_uploads_per_task, uploads.size());
            List<ResourceUpload> chunkUploads = uploads.subList(chunkStart, chunkEnd);
            List<Integer> useIndices = resolveUseIndices(framePlan, passIdentifier, chunkUploads);
            List<Long> chunkIdentifiers = new ArrayList<>(chunkEnd - chunkStart);
            for (ResourceUpload chunkUpload : chunkUploads) {
                chunkIdentifiers.add(chunkUpload.getUploadIdentifier());
            }
            taskBuilder.appendUploadTask(batchIdentifier, executionOrderKey, chunkIdentifiers,
                    useIndices, recordingDependencyIdentifiers);
            executionOrderKey++;
            appendedTaskCount++;
        }
        return appendedTaskCount;
    }

    /**
     * @return List<Integer> Frozen use indices this pass owns, in plan order
     */
    private static List<Integer> resolveUseIndices(FramePlan framePlan, long passIdentifier,
                                                   List<ResourceUpload> uploads)
            throws RenderingOperationException {
        List<PlannedResourceUse> plannedUses = framePlan.getResourceUses();
        List<Integer> useIndices = new ArrayList<>();
        for (int useIndex = 0; useIndex < plannedUses.size(); useIndex++) {
            PlannedResourceUse use = plannedUses.get(useIndex);
            if (use.getPassIdentifier() != passIdentifier) {
                continue;
            }
            if (coversAnyUpload(use, uploads)) {
                useIndices.add(useIndex);
            }
        }
        for (ResourceUpload upload : uploads) {
            boolean isCovered = false;
            for (Integer useIndex : useIndices) {
                PlannedResourceUse use = plannedUses.get(useIndex);
                if (use.getResourceHandle().equals(upload.getTargetHandle())
                        && use.getRange().contains(upload.getTargetRange())) {
                    isCovered = true;
                    break;
                }
            }
            if (!isCovered) {
                throw new RenderingOperationException(new RenderingFailure(
                        RenderingErrorCode.UNDECLARED_ACCESS, null, passIdentifier,
                        upload.getTargetHandle(), "uploadDrawer",
                        "upload target has no frozen write use of this pass", null));
            }
        }
        return useIndices;
    }

    private static boolean coversAnyUpload(PlannedResourceUse use, List<ResourceUpload> uploads) {
        for (ResourceUpload upload : uploads) {
            if (use.getResourceHandle().equals(upload.getTargetHandle())
                    && use.getRange().contains(upload.getTargetRange())) {
                return true;
            }
        }
        return false;
    }
}
