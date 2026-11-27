package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTask;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.SubmissionBatchDescription;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.PreparedRenderingScope;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; writes into the caller's arena-backed request buffer.
 * Encodes one frozen plan, one resource request batch and one task batch as the 0.2 realize and
 * enqueue requests. Section windows are derived from the exact row order this class writes, and a
 * plan whose per-pass uses are not contiguous is reported instead of being re-indexed, because the
 * task windows must keep addressing the plan's own use order.
 */
public final class RenderingFrameRequestEncoder {
    /**
     * @note ThreadSafety: Called on the encoding thread inside one realize envelope.
     * Writes the material sections of a realize request. They belong between the resource sections
     * and DATA_BYTES, so the encoder calls this hook at exactly that point instead of appending.
     */
    @FunctionalInterface
    public interface MaterialSectionWriter {
        /**
         * @param RenderingRequestWriter writer Writer positioned after the resource sections
         * @throws RenderingOperationException When a section cannot be written
         */
        void writeMaterialSections(RenderingRequestWriter writer)
                throws RenderingOperationException;

        /**
         * @return java.util.List<byte[]> Shader module bytes the material sections point at, in the
         *         order their offsets assume; the encoder writes them at the start of DATA_BYTES
         */
        default java.util.List<byte[]> moduleBytes() {
            return java.util.List.of();
        }
    }

    /** Operation code of a realize request. */
    public static final int m_operation_realize = 2;
    /** Operation code of an enqueue request. */
    public static final int m_operation_enqueue = 3;

    private static final ValueLayout.OfInt m_little_endian_int =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_little_endian_long =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private RenderingFrameRequestEncoder() {
    }

    /**
     * @param RenderingRequestWriter writer Writer on an empty envelope
     * @param long requestSequence Request sequence of the execution
     * @param ExecutionIdentity identity Execution identity
     * @param FramePlan framePlan Frozen plan
     * @param ResourceRequestBatch requestBatch Physical requirements of the execution
     * @throws RenderingOperationException When a record cannot be encoded or the plan order cannot
     *         be expressed with contiguous windows
     */
    public static void writeRealize(RenderingRequestWriter writer, long requestSequence,
                                    ExecutionIdentity identity, FramePlan framePlan,
                                    ResourceRequestBatch requestBatch)
            throws RenderingOperationException {
        writeRealize(writer, requestSequence, identity, framePlan, requestBatch, null);
    }

    /**
     * @param RenderingRequestWriter writer Writer on an empty envelope
     * @param long requestSequence Request sequence of the execution
     * @param ExecutionIdentity identity Execution identity
     * @param FramePlan framePlan Frozen plan
     * @param ResourceRequestBatch requestBatch Physical requirements of the execution
     * @param MaterialSectionWriter materialSectionWriter Material sections to write between the
     *        resource sections and DATA_BYTES, or null when the frame declares none
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static void writeRealize(RenderingRequestWriter writer, long requestSequence,
                                    ExecutionIdentity identity, FramePlan framePlan,
                                    ResourceRequestBatch requestBatch,
                                    MaterialSectionWriter materialSectionWriter)
            throws RenderingOperationException {
        Objects.requireNonNull(writer, "writer");
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(requestBatch, "requestBatch");
        writer.writeHeader(m_operation_realize, requestSequence, identity, 0L);

        List<PassPlanWindows> windows = buildPassWindows(framePlan);
        writePlannedPassSection(writer, framePlan, windows);
        writePlannedUseSection(writer, framePlan);
        writeSynchronizationSection(writer, windows);
        writeIdentifierSection(writer, windows);
        writeScopeSections(writer, framePlan, windows);
        writeResourceSections(writer, requestBatch);
        java.util.List<byte[]> materialModuleBytes = java.util.List.of();
        if (materialSectionWriter != null) {
            /* Material sections (26-32) must precede DATA_BYTES (33) and follow the resources. */
            materialSectionWriter.writeMaterialSections(writer);
            materialModuleBytes = materialSectionWriter.moduleBytes();
        }
        writeOutputUploadAndDataSections(writer, framePlan, requestBatch, materialModuleBytes);
    }

    /**
     * @param RenderingRequestWriter writer Writer on an empty envelope
     * @param long requestSequence Request sequence of the execution
     * @param ExecutionIdentity identity Execution identity
     * @param long frameTableToken Frame table token published by the realize response
     * @param FramePlan framePlan Frozen plan
     * @param RenderTaskBatch taskBatch Tasks of the execution
     * @param List<ResourceRequestEntry> entries Requested resources of the execution
     * @param ReadbackDeclaration readback Explicit readback, or null
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static void writeEnqueue(RenderingRequestWriter writer, long requestSequence,
                                    ExecutionIdentity identity, long frameTableToken,
                                    FramePlan framePlan, RenderTaskBatch taskBatch,
                                    List<ResourceRequestEntry> entries,
                                    ReadbackDeclaration readback)
            throws RenderingOperationException {
        writeEnqueue(writer, requestSequence, identity, frameTableToken, framePlan, taskBatch,
                entries, readback, List.of(), List.of());
    }

    /**
     * @param RenderingRequestWriter writer Writer on an empty envelope
     * @param long requestSequence Request sequence of the execution
     * @param ExecutionIdentity identity Execution identity
     * @param long frameTableToken Frame table token published by the realize response
     * @param FramePlan framePlan Frozen plan
     * @param RenderTaskBatch taskBatch Tasks of the execution
     * @param List<ResourceRequestEntry> entries Requested resources of the execution
     * @param ReadbackDeclaration readback Explicit readback, or null
     * @param List<SlotSelection> bindingSlots Binding slots the material sections were chosen for
     * @param List<SlotSelection> pipelineSlots Pipeline slots the material sections were chosen for
     * @throws RenderingOperationException When a record cannot be encoded
     */
    public static void writeEnqueue(RenderingRequestWriter writer, long requestSequence,
                                    ExecutionIdentity identity, long frameTableToken,
                                    FramePlan framePlan, RenderTaskBatch taskBatch,
                                    List<ResourceRequestEntry> entries,
                                    ReadbackDeclaration readback,
                                    List<SlotSelection> bindingSlots,
                                    List<SlotSelection> pipelineSlots)
            throws RenderingOperationException {
        Objects.requireNonNull(writer, "writer");
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(framePlan, "framePlan");
        Objects.requireNonNull(taskBatch, "taskBatch");
        Objects.requireNonNull(entries, "entries");
        if (frameTableToken <= 0L) {
            throw failure("writeEnqueue", "frame table token must be positive");
        }
        writer.writeHeader(m_operation_enqueue, requestSequence, identity, frameTableToken);

        List<RenderTask> tasks = taskBatch.getTasks();
        writeResourceSlotSection(writer, entries);
        List<Long> useIndexRows = new ArrayList<>();
        List<int[]> taskUseWindows = new ArrayList<>();
        List<Long> uploadRows = new ArrayList<>();
        List<int[]> taskUploadWindows = new ArrayList<>();
        for (RenderTask task : tasks) {
            int useFirstIndex = useIndexRows.size();
            for (Integer useIndex : task.getResourceUseIndices()) {
                useIndexRows.add((long) useIndex);
            }
            taskUseWindows.add(new int[] {useFirstIndex,
                    useIndexRows.size() - useFirstIndex});
            int uploadFirstIndex = uploadRows.size();
            uploadRows.addAll(task.getUploadIdentifiers());
            taskUploadWindows.add(new int[] {uploadFirstIndex,
                    uploadRows.size() - uploadFirstIndex});
        }
        writeUseIndexSection(writer, useIndexRows);
        writeUploadIdentifierSection(writer, uploadRows);
        writeCommandStreamSections(writer, taskBatch);
        writeTaskSection(writer, tasks, taskUseWindows, taskUploadWindows);
        writeSubmissionBatchSection(writer, tasks, taskBatch.getSubmissionBatches(),
                taskUseWindows);
        writeExecutionDependencySection(writer, taskBatch);
        writeSlotSelectionSection(writer, RenderingProtocolSection.m_binding_slots, bindingSlots);
        writeSlotSelectionSection(writer, RenderingProtocolSection.m_pipeline_slots,
                pipelineSlots);
        if (readback != null) {
            writeReadbackSections(writer, readback);
        }
    }

    /**
     * @param RenderingRequestWriter writer Writer on the current envelope
     * @param int sectionType Section that carries the selections
     * @param List<SlotSelection> selections Selections to write, in the order the frame will address
     * @throws RenderingOperationException When a selectable record cannot be written
     */
    private static void writeSlotSelectionSection(RenderingRequestWriter writer, int sectionType,
                                                  List<SlotSelection> selections)
            throws RenderingOperationException {
        Objects.requireNonNull(selections, "selections");
        if (selections.isEmpty()) {
            return;
        }
        MemorySegment section = writer.beginSection(sectionType,
                (int) SlotSelection.m_byte_size, selections.size());
        for (int selectionIndex = 0; selectionIndex < selections.size(); selectionIndex++) {
            SlotSelection selection = selections.get(selectionIndex);
            long rowOffset = (long) selectionIndex * SlotSelection.m_byte_size;
            section.set(m_little_endian_long, rowOffset, selection.getSelectionIdentifier());
            section.set(m_little_endian_long, rowOffset + 8L, selection.getPlanIdentifier());
        }
    }

    private static List<PassPlanWindows> buildPassWindows(FramePlan framePlan)
            throws RenderingOperationException {
        Map<Long, List<Integer>> useIndicesByPass = new LinkedHashMap<>();
        for (int useIndex = 0; useIndex < framePlan.getResourceUses().size(); useIndex++) {
            PlannedResourceUse use = framePlan.getResourceUses().get(useIndex);
            useIndicesByPass.computeIfAbsent(use.getPassIdentifier(),
                    key -> new ArrayList<>()).add(useIndex);
        }
        List<PassPlanWindows> windows = new ArrayList<>();
        for (PlannedPass pass : framePlan.getPasses()) {
            PassPlanWindows passWindows = new PassPlanWindows();
            List<Integer> passUses = useIndicesByPass.getOrDefault(pass.getPassIdentifier(),
                    List.of());
            requireContiguous(pass.getPassIdentifier(), passUses);
            passWindows.m_use_first_index = passUses.isEmpty() ? 0 : passUses.get(0);
            passWindows.m_use_count = passUses.size();
            passWindows.m_predecessors.addAll(pass.getIncomingPassIdentifiers());
            for (var requirement : framePlan.getSynchronizationRequirements()) {
                if (requirement.getSourcePassIdentifier() == pass.getPassIdentifier()
                        || requirement.getDestinationPassIdentifier()
                                == pass.getPassIdentifier()) {
                    passWindows.m_synchronizations.add(requirement);
                }
            }
            windows.add(passWindows);
        }
        return windows;
    }

    private static void writePlannedPassSection(RenderingRequestWriter writer, FramePlan framePlan,
                                                List<PassPlanWindows> windows)
            throws RenderingOperationException {
        int scopeFirstIndex = 0;
        int synchronizationFirstIndex = 0;
        int predecessorFirstIndex = 0;
        List<PlannedPass> passes = framePlan.getPasses();
        MemorySegment passesSegment = writer.beginSection(
                RenderingProtocolSection.m_planned_passes,
                RenderingProtocolRecordLayout.m_planned_pass_stride, passes.size());
        for (int passIndex = 0; passIndex < passes.size(); passIndex++) {
            PlannedPass pass = passes.get(passIndex);
            PassPlanWindows passWindows = windows.get(passIndex);
            RenderingProtocolRecords.writePlannedPass(passesSegment,
                    (long) passIndex * RenderingProtocolRecordLayout.m_planned_pass_stride,
                    pass.getPassIdentifier(), pass.getStableOrderIndex(),
                    pass.getExecutionOrderIndex(), pass.getExecutionDomain(), 0,
                    new RenderingProtocolRecords.IndexWindow(scopeFirstIndex,
                            pass.getPreparedPass().getRenderingScopes().size()),
                    new RenderingProtocolRecords.IndexWindow(passWindows.m_use_first_index,
                            passWindows.m_use_count),
                    new RenderingProtocolRecords.IndexWindow(predecessorFirstIndex,
                            passWindows.m_predecessors.size()),
                    new RenderingProtocolRecords.IndexWindow(synchronizationFirstIndex,
                            passWindows.m_synchronizations.size()));
            scopeFirstIndex += pass.getPreparedPass().getRenderingScopes().size();
            synchronizationFirstIndex += passWindows.m_synchronizations.size();
            predecessorFirstIndex += passWindows.m_predecessors.size();
        }
    }

    private static void writePlannedUseSection(RenderingRequestWriter writer, FramePlan framePlan)
            throws RenderingOperationException {
        List<PlannedResourceUse> uses = framePlan.getResourceUses();
        if (uses.isEmpty()) {
            return;
        }
        MemorySegment usesSegment = writer.beginSection(
                RenderingProtocolSection.m_planned_resource_uses,
                RenderingProtocolRecordLayout.m_planned_resource_use_stride, uses.size());
        for (int useIndex = 0; useIndex < uses.size(); useIndex++) {
            RenderingProtocolRecords.writePlannedResourceUse(usesSegment,
                    (long) useIndex
                            * RenderingProtocolRecordLayout.m_planned_resource_use_stride,
                    uses.get(useIndex));
        }
    }

    private static void writeSynchronizationSection(RenderingRequestWriter writer,
                                                     List<PassPlanWindows> windows)
            throws RenderingOperationException {
        List<BarriEww.Core.Rendering.Graph.SynchronizationRequirement> requirements =
                new ArrayList<>();
        for (PassPlanWindows passWindows : windows) {
            requirements.addAll(passWindows.m_synchronizations);
        }
        if (requirements.isEmpty()) {
            return;
        }
        MemorySegment section = writer.beginSection(
                RenderingProtocolSection.m_synchronization_requirements,
                RenderingProtocolRecordLayout.m_synchronization_requirement_stride,
                requirements.size());
        for (int rowIndex = 0; rowIndex < requirements.size(); rowIndex++) {
            RenderingProtocolRecords.writeSynchronizationRequirement(section,
                    (long) rowIndex
                            * RenderingProtocolRecordLayout.m_synchronization_requirement_stride,
                    requirements.get(rowIndex));
        }
    }

    private static void writeIdentifierSection(RenderingRequestWriter writer,
                                                List<PassPlanWindows> windows)
            throws RenderingOperationException {
        List<Long> identifiers = new ArrayList<>();
        for (PassPlanWindows passWindows : windows) {
            identifiers.addAll(passWindows.m_predecessors);
        }
        if (identifiers.isEmpty()) {
            return;
        }
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_identifiers,
                RenderingProtocolRecordLayout.m_identifier_stride, identifiers.size());
        for (int identifierIndex = 0; identifierIndex < identifiers.size(); identifierIndex++) {
            section.set(m_little_endian_long,
                    (long) identifierIndex * RenderingProtocolRecordLayout.m_identifier_stride,
                    identifiers.get(identifierIndex));
        }
    }

    private static void writeScopeSections(RenderingRequestWriter writer, FramePlan framePlan,
                                           List<PassPlanWindows> windows)
            throws RenderingOperationException {
        List<PreparedRenderingScope> scopes = new ArrayList<>();
        List<Long> scopePassIdentifiers = new ArrayList<>();
        for (int passIndex = 0; passIndex < framePlan.getPasses().size(); passIndex++) {
            PlannedPass pass = framePlan.getPasses().get(passIndex);
            for (PreparedRenderingScope scope : pass.getPreparedPass().getRenderingScopes()) {
                scopes.add(scope);
                scopePassIdentifiers.add(pass.getPassIdentifier());
            }
        }
        if (scopes.isEmpty()) {
            return;
        }
        List<AttachmentConfiguration> attachments = new ArrayList<>();
        List<Long> attachmentPassIdentifiers = new ArrayList<>();
        List<Long> attachmentScopeIdentifiers = new ArrayList<>();
        List<int[]> attachmentWindows = new ArrayList<>();
        for (int scopeIndex = 0; scopeIndex < scopes.size(); scopeIndex++) {
            int firstAttachmentIndex = attachments.size();
            for (AttachmentConfiguration attachment : allAttachmentsOf(scopes.get(scopeIndex))) {
                attachments.add(attachment);
                attachmentPassIdentifiers.add(scopePassIdentifiers.get(scopeIndex));
                attachmentScopeIdentifiers.add(scopes.get(scopeIndex).getScopeIdentifier());
            }
            attachmentWindows.add(new int[] {firstAttachmentIndex,
                    attachments.size() - firstAttachmentIndex});
        }
        MemorySegment scopeSection = writer.beginSection(
                RenderingProtocolSection.m_rendering_scopes,
                RenderingProtocolRecordLayout.m_rendering_scope_stride, scopes.size());
        for (int scopeIndex = 0; scopeIndex < scopes.size(); scopeIndex++) {
            PreparedRenderingScope scope = scopes.get(scopeIndex);
            RenderingProtocolRecords.writeRenderingScope(scopeSection,
                    (long) scopeIndex * RenderingProtocolRecordLayout.m_rendering_scope_stride,
                    scopePassIdentifiers.get(scopeIndex), scope.getScopeIdentifier(),
                    scope.getAttachmentConfiguration().getRenderArea()
                            .orElse(new RenderArea(0, 0, 1, 1)),
                    new RenderingProtocolRecords.IndexWindow(attachmentWindows.get(scopeIndex)[0],
                            attachmentWindows.get(scopeIndex)[1]));
        }
        MemorySegment attachmentSection = writer.beginSection(
                RenderingProtocolSection.m_pass_attachments,
                RenderingProtocolRecordLayout.m_pass_attachment_stride, attachments.size());
        for (int attachmentIndex = 0; attachmentIndex < attachments.size();
                attachmentIndex++) {
            RenderingProtocolRecords.writePassAttachment(attachmentSection,
                    (long) attachmentIndex
                            * RenderingProtocolRecordLayout.m_pass_attachment_stride,
                    attachmentPassIdentifiers.get(attachmentIndex),
                    attachmentScopeIdentifiers.get(attachmentIndex),
                    attachments.get(attachmentIndex));
        }
    }

    private static void writeResourceSections(RenderingRequestWriter writer,
                                              ResourceRequestBatch requestBatch)
            throws RenderingOperationException {
        List<ResourceRequestEntry> entries = requestBatch.getEntries();
        if (entries.isEmpty()) {
            return;
        }
        List<ImageResourceDescription> images = new ArrayList<>();
        List<BufferResourceDescription> buffers = new ArrayList<>();
        List<ResourceRange> ranges = new ArrayList<>();
        List<int[]> descriptionIndexes = new ArrayList<>();
        List<int[]> rangeWindows = new ArrayList<>();
        List<int[]> completionWindows = new ArrayList<>();
        int completionCount = 0;
        for (ResourceRequestEntry entry : entries) {
            int rangeFirstIndex = ranges.size();
            ranges.addAll(entry.getInitialContentRanges());
            rangeWindows.add(new int[] {rangeFirstIndex, ranges.size() - rangeFirstIndex});
            completionWindows.add(new int[] {completionCount,
                    entry.getProducerCompletions().size()});
            completionCount += entry.getProducerCompletions().size();
            ResourceDescription description = entry.getDescription();
            if (description instanceof ImageResourceDescription imageDescription) {
                descriptionIndexes.add(new int[] {images.size(), 0});
                images.add(imageDescription);
            } else if (description instanceof BufferResourceDescription bufferDescription) {
                descriptionIndexes.add(new int[] {buffers.size(), 1});
                buffers.add(bufferDescription);
            } else {
                throw failure("writeRealize", "unsupported resource description type "
                        + description.getClass().getSimpleName());
            }
        }
        MemorySegment requestSection = writer.beginSection(
                RenderingProtocolSection.m_resource_requests,
                RenderingProtocolRecordLayout.m_resource_request_stride, entries.size());
        for (int entryIndex = 0; entryIndex < entries.size(); entryIndex++) {
            RenderingProtocolRecords.writeResourceRequest(requestSection,
                    (long) entryIndex * RenderingProtocolRecordLayout.m_resource_request_stride,
                    entries.get(entryIndex), descriptionIndexes.get(entryIndex)[0],
                    new RenderingProtocolRecords.IndexWindow(rangeWindows.get(entryIndex)[0],
                            rangeWindows.get(entryIndex)[1]),
                    new RenderingProtocolRecords.IndexWindow(
                            completionWindows.get(entryIndex)[0],
                            completionWindows.get(entryIndex)[1]));
        }
        if (!images.isEmpty()) {
            MemorySegment imageSection = writer.beginSection(
                    RenderingProtocolSection.m_image_descriptions,
                    RenderingProtocolRecordLayout.m_image_description_stride, images.size());
            for (int imageIndex = 0; imageIndex < images.size(); imageIndex++) {
                RenderingProtocolRecords.writeImageDescription(imageSection,
                        (long) imageIndex
                                * RenderingProtocolRecordLayout.m_image_description_stride,
                        images.get(imageIndex));
            }
        }
        if (!buffers.isEmpty()) {
            MemorySegment bufferSection = writer.beginSection(
                    RenderingProtocolSection.m_buffer_descriptions,
                    RenderingProtocolRecordLayout.m_buffer_description_stride, buffers.size());
            for (int bufferIndex = 0; bufferIndex < buffers.size(); bufferIndex++) {
                RenderingProtocolRecords.writeBufferDescription(bufferSection,
                        (long) bufferIndex
                                * RenderingProtocolRecordLayout.m_buffer_description_stride,
                        buffers.get(bufferIndex));
            }
        }
        if (!ranges.isEmpty()) {
            MemorySegment rangeSection = writer.beginSection(
                    RenderingProtocolSection.m_resource_ranges,
                    RenderingProtocolRecordLayout.m_resource_range_byte_size, ranges.size());
            for (int rangeIndex = 0; rangeIndex < ranges.size(); rangeIndex++) {
                RenderingProtocolRecords.writeResourceRange(rangeSection,
                        (long) rangeIndex
                                * RenderingProtocolRecordLayout.m_resource_range_byte_size,
                        ranges.get(rangeIndex));
            }
        }
        if (completionCount > 0) {
            MemorySegment completionSection = writer.beginSection(
                    RenderingProtocolSection.m_completion_tokens,
                    RenderingProtocolRecordLayout.m_completion_token_byte_size,
                    completionCount);
            int completionIndex = 0;
            for (ResourceRequestEntry entry : entries) {
                for (var token : entry.getProducerCompletions()) {
                    RenderingProtocolRecords.writeCompletionToken(completionSection,
                            (long) completionIndex
                                    * RenderingProtocolRecordLayout
                                            .m_completion_token_byte_size,
                            token);
                    completionIndex++;
                }
            }
        }
    }

    private static void writeOutputUploadAndDataSections(RenderingRequestWriter writer,
                                                         FramePlan framePlan,
                                                         ResourceRequestBatch requestBatch)
            throws RenderingOperationException {
        writeOutputUploadAndDataSections(writer, framePlan, requestBatch, List.of());
    }

    private static void writeOutputUploadAndDataSections(RenderingRequestWriter writer,
                                                         FramePlan framePlan,
                                                         ResourceRequestBatch requestBatch,
                                                         List<byte[]> materialModuleBytes)
            throws RenderingOperationException {
        List<ResourceUpload> uploads = requestBatch.getUploads();
        long uploadByteCount = 0L;
        for (ResourceUpload upload : uploads) {
            uploadByteCount = Math.addExact(uploadByteCount, upload.getContentBytes().length);
        }
        long materialByteCount = 0L;
        for (byte[] materialBytes : materialModuleBytes) {
            materialByteCount = Math.addExact(materialByteCount, materialBytes.length);
        }
        List<byte[]> outputNames = new ArrayList<>();
        long outputNameByteCount = 0L;
        for (var output : framePlan.getOutputDeclarations()) {
            byte[] nameBytes = output.getOutputName().getBytes(StandardCharsets.UTF_8);
            outputNames.add(nameBytes);
            outputNameByteCount = Math.addExact(outputNameByteCount, nameBytes.length);
        }
        if (!uploads.isEmpty()) {
            MemorySegment uploadSection = writer.beginSection(
                    RenderingProtocolSection.m_resource_uploads,
                    RenderingProtocolRecordLayout.m_resource_upload_stride, uploads.size());
            long blobOffset = 0L;
            for (int uploadIndex = 0; uploadIndex < uploads.size(); uploadIndex++) {
                ResourceUpload upload = uploads.get(uploadIndex);
                RenderingProtocolRecords.writeResourceUpload(uploadSection,
                        (long) uploadIndex
                                * RenderingProtocolRecordLayout.m_resource_upload_stride,
                        upload, blobOffset, upload.getContentBytes().length);
                blobOffset += upload.getContentBytes().length;
            }
        }
        var lifetimes = framePlan.getResourceLifetimes();
        if (!lifetimes.isEmpty()) {
            MemorySegment lifetimeSection = writer.beginSection(
                    RenderingProtocolSection.m_resource_lifetimes,
                    RenderingProtocolRecordLayout.m_resource_lifetime_stride, lifetimes.size());
            for (int lifetimeIndex = 0; lifetimeIndex < lifetimes.size(); lifetimeIndex++) {
                RenderingProtocolRecords.writeResourceLifetime(lifetimeSection,
                        (long) lifetimeIndex
                                * RenderingProtocolRecordLayout.m_resource_lifetime_stride,
                        lifetimes.get(lifetimeIndex));
            }
        }
        var outputs = framePlan.getOutputDeclarations();
        if (!outputs.isEmpty()) {
            MemorySegment outputSection = writer.beginSection(
                    RenderingProtocolSection.m_graph_outputs,
                    RenderingProtocolRecordLayout.m_graph_output_stride, outputs.size());
            long nameOffset = materialByteCount + uploadByteCount;
            for (int outputIndex = 0; outputIndex < outputs.size(); outputIndex++) {
                byte[] nameBytes = outputNames.get(outputIndex);
                RenderingProtocolRecords.writeGraphOutput(outputSection,
                        (long) outputIndex
                                * RenderingProtocolRecordLayout.m_graph_output_stride,
                        outputs.get(outputIndex), nameOffset, nameBytes.length);
                nameOffset += nameBytes.length;
            }
        }
        long dataByteCount = materialByteCount + uploadByteCount + outputNameByteCount;
        if (dataByteCount == 0L) {
            return;
        }
        MemorySegment dataBytes = writer.beginSection(
                RenderingProtocolSection.m_data_bytes, 1, dataByteCount);
        long byteOffset = 0L;
        /* Material modules come first so the shader blob offsets (relative to this section) hold. */
        for (byte[] materialBytes : materialModuleBytes) {
            for (int byteIndex = 0; byteIndex < materialBytes.length; byteIndex++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset + byteIndex,
                        materialBytes[byteIndex]);
            }
            byteOffset += materialBytes.length;
        }
        for (ResourceUpload upload : uploads) {
            byte[] contentBytes = upload.getContentBytes();
            for (int contentIndex = 0; contentIndex < contentBytes.length; contentIndex++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset + contentIndex,
                        contentBytes[contentIndex]);
            }
            byteOffset += contentBytes.length;
        }
        for (byte[] nameBytes : outputNames) {
            for (int nameIndex = 0; nameIndex < nameBytes.length; nameIndex++) {
                dataBytes.set(ValueLayout.JAVA_BYTE, byteOffset + nameIndex, nameBytes[nameIndex]);
            }
            byteOffset += nameBytes.length;
        }
    }

    private static void writeResourceSlotSection(RenderingRequestWriter writer,
                                                 List<ResourceRequestEntry> entries)
            throws RenderingOperationException {
        if (entries.isEmpty()) {
            return;
        }
        MemorySegment slotSection = writer.beginSection(
                RenderingProtocolSection.m_resource_slots,
                RenderingProtocolRecordLayout.m_resource_slot_stride, entries.size());
        for (int entryIndex = 0; entryIndex < entries.size(); entryIndex++) {
            ResourceRequestEntry entry = entries.get(entryIndex);
            RenderingProtocolRecords.writeResourceSlot(slotSection,
                    (long) entryIndex * RenderingProtocolRecordLayout.m_resource_slot_stride,
                    entry.getResourceHandle(), firstRangeOf(entry), viewFormatOf(entry),
                    viewKindOf(entry.getResourceHandle()), entryIndex + 1L);
        }
    }

    private static void writeUseIndexSection(RenderingRequestWriter writer, List<Long> useRows)
            throws RenderingOperationException {
        if (useRows.isEmpty()) {
            return;
        }
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_use_indices,
                RenderingProtocolRecordLayout.m_use_index_stride, useRows.size());
        for (int rowIndex = 0; rowIndex < useRows.size(); rowIndex++) {
            section.set(m_little_endian_int,
                    (long) rowIndex * RenderingProtocolRecordLayout.m_use_index_stride,
                    useRows.get(rowIndex).intValue());
        }
    }

    private static void writeUploadIdentifierSection(RenderingRequestWriter writer,
                                                     List<Long> uploadRows)
            throws RenderingOperationException {
        if (uploadRows.isEmpty()) {
            return;
        }
        MemorySegment section = writer.beginSection(RenderingProtocolSection.m_identifiers,
                RenderingProtocolRecordLayout.m_identifier_stride, uploadRows.size());
        for (int rowIndex = 0; rowIndex < uploadRows.size(); rowIndex++) {
            section.set(m_little_endian_long,
                    (long) rowIndex * RenderingProtocolRecordLayout.m_identifier_stride,
                    uploadRows.get(rowIndex));
        }
    }

    private static void writeCommandStreamSections(RenderingRequestWriter writer,
                                                   RenderTaskBatch taskBatch)
            throws RenderingOperationException {
        List<MemorySegment> streams = taskBatch.getCommandStreams();
        if (streams.isEmpty()) {
            return;
        }
        long totalByteCount = 0L;
        for (MemorySegment stream : streams) {
            totalByteCount += stream.byteSize();
        }
        if (totalByteCount > 0L) {
            MemorySegment commandBytes = writer.beginSection(
                    RenderingProtocolSection.m_command_bytes, 1, totalByteCount);
            long writeOffset = 0L;
            for (MemorySegment stream : streams) {
                MemorySegment.copy(stream, 0L, commandBytes, writeOffset, stream.byteSize());
                writeOffset += stream.byteSize();
            }
        }
        MemorySegment streamSection = writer.beginSection(
                RenderingProtocolSection.m_command_streams,
                RenderingProtocolRecordLayout.m_command_stream_stride, streams.size());
        long blobOffset = 0L;
        for (int streamIndex = 0; streamIndex < streams.size(); streamIndex++) {
            MemorySegment stream = streams.get(streamIndex);
            RenderingProtocolRecords.writeCommandStream(streamSection,
                    (long) streamIndex * RenderingProtocolRecordLayout.m_command_stream_stride,
                    blobOffset, stream.byteSize());
            blobOffset += stream.byteSize();
        }
    }

    private static void writeTaskSection(RenderingRequestWriter writer, List<RenderTask> tasks,
                                         List<int[]> taskUseWindows,
                                         List<int[]> taskUploadWindows)
            throws RenderingOperationException {
        /* The section must exist even with zero tasks: a batch whose work is its rendering scope
           publishes no task, and the protocol still expects the (empty) task table. */
        MemorySegment taskSection = writer.beginSection(
                RenderingProtocolSection.m_render_tasks,
                RenderingProtocolRecordLayout.m_render_task_stride, tasks.size());
        for (int taskIndex = 0; taskIndex < tasks.size(); taskIndex++) {
            RenderTask task = tasks.get(taskIndex);
            RenderingProtocolRecords.writeRenderTask(taskSection,
                    (long) taskIndex * RenderingProtocolRecordLayout.m_render_task_stride,
                    task.getTaskIdentifier(), task.getPassIdentifier(),
                    task.getSubmissionBatchIdentifier(), task.getExecutionOrderKey(),
                    task.getRenderingScopeIdentifier(), task.getCommandStreamIndex(),
                    task.getTaskKind().getProtocolValue(),
                    new RenderingProtocolRecords.IndexWindow(taskUseWindows.get(taskIndex)[0],
                            taskUseWindows.get(taskIndex)[1]),
                    new RenderingProtocolRecords.IndexWindow(0, 0), 0,
                    new RenderingProtocolRecords.IndexWindow(taskUploadWindows.get(taskIndex)[0],
                            taskUploadWindows.get(taskIndex)[1]));
        }
    }

    private static void writeSubmissionBatchSection(RenderingRequestWriter writer,
                                                    List<RenderTask> tasks,
                                                    List<SubmissionBatchDescription> batches,
                                                    List<int[]> taskUseWindows)
            throws RenderingOperationException {
        Map<Long, Integer> taskRowIndexes = new HashMap<>();
        for (int taskIndex = 0; taskIndex < tasks.size(); taskIndex++) {
            taskRowIndexes.put(tasks.get(taskIndex).getTaskIdentifier(), taskIndex);
        }
        Map<Long, Integer> batchRowIndexes = new HashMap<>();
        for (int batchIndex = 0; batchIndex < batches.size(); batchIndex++) {
            batchRowIndexes.put(batches.get(batchIndex).getSubmissionBatchIdentifier(),
                    batchIndex);
        }
        MemorySegment batchSection = writer.beginSection(
                RenderingProtocolSection.m_submission_batches,
                RenderingProtocolRecordLayout.m_submission_batch_stride, batches.size());
        for (int batchIndex = 0; batchIndex < batches.size(); batchIndex++) {
            SubmissionBatchDescription batch = batches.get(batchIndex);
            List<Integer> taskRows = new ArrayList<>();
            int useFirstIndex = Integer.MAX_VALUE;
            int useLastIndex = -1;
            for (Long taskIdentifier : batch.getTaskIdentifiers()) {
                Integer taskRow = taskRowIndexes.get(taskIdentifier);
                if (taskRow == null) {
                    throw failure("writeEnqueue",
                            "submission batch names an unknown task " + taskIdentifier);
                }
                taskRows.add(taskRow);
                int[] useWindow = taskUseWindows.get(taskRow);
                if (useWindow[1] > 0) {
                    useFirstIndex = Math.min(useFirstIndex, useWindow[0]);
                    useLastIndex = Math.max(useLastIndex, useWindow[0] + useWindow[1] - 1);
                }
            }
            int[] taskWindow = contiguousWindow(taskRows, "submission batch tasks");
            List<Integer> predecessorRows = new ArrayList<>();
            for (Long predecessorIdentifier : batch.getPredecessorBatchIdentifiers()) {
                Integer predecessorRow = batchRowIndexes.get(predecessorIdentifier);
                if (predecessorRow == null) {
                    throw failure("writeEnqueue",
                            "submission batch names an unknown predecessor "
                                    + predecessorIdentifier);
                }
                predecessorRows.add(predecessorRow);
            }
            int[] predecessorWindow = contiguousWindow(predecessorRows, "batch predecessors");
            int useCount = useLastIndex >= 0 ? useLastIndex - useFirstIndex + 1 : 0;
            RenderingProtocolRecords.writeSubmissionBatch(batchSection,
                    (long) batchIndex
                            * RenderingProtocolRecordLayout.m_submission_batch_stride,
                    batch.getSubmissionBatchIdentifier(), batch.getPassIdentifier(),
                    batch.getStableOrderIndex(),
                    new RenderingProtocolRecords.IndexWindow(taskWindow[0], taskWindow[1]),
                    new RenderingProtocolRecords.IndexWindow(predecessorWindow[0],
                            predecessorWindow[1]),
                    new RenderingProtocolRecords.IndexWindow(useCount == 0 ? 0 : useFirstIndex,
                            useCount), 0);
        }
    }

    private static void writeExecutionDependencySection(RenderingRequestWriter writer,
                                                        RenderTaskBatch taskBatch)
            throws RenderingOperationException {
        var dependencies = taskBatch.getExecutionDependencies();
        if (dependencies.isEmpty()) {
            return;
        }
        /* A dependency names a predecessor ticket token, and a token is only minted by the runtime
           that owns the predecessor. Encoding one without that runtime would invent an identity. */
        throw failure("writeEnqueue",
                "execution dependencies need a runtime-owned ticket token; this request has none");
    }

    private static void writeReadbackSections(RenderingRequestWriter writer,
                                              ReadbackDeclaration readback)
            throws RenderingOperationException {
        byte[] nameBytes = readback.getOutputNameBytes();
        MemorySegment dataBytes = writer.beginSection(
                RenderingProtocolSection.m_data_bytes, 1, nameBytes.length);
        for (int nameIndex = 0; nameIndex < nameBytes.length; nameIndex++) {
            dataBytes.set(ValueLayout.JAVA_BYTE, nameIndex, nameBytes[nameIndex]);
        }
        MemorySegment readbackSection = writer.beginSection(
                RenderingProtocolSection.m_readback_request,
                RenderingProtocolRecordLayout.m_readback_request_stride, 1L);
        RenderingProtocolRecords.writeReadbackRequest(readbackSection, 0L, 0L, nameBytes.length,
                readback.getByteOffset(), readback.getByteCount());
    }

    private static int[] contiguousWindow(List<Integer> rows, String description)
            throws RenderingOperationException {
        if (rows.isEmpty()) {
            return new int[] {0, 0};
        }
        int firstRow = rows.get(0);
        for (int offset = 1; offset < rows.size(); offset++) {
            if (rows.get(offset) != firstRow + offset) {
                throw failure("writeEnqueue",
                        description + " are not contiguous rows");
            }
        }
        return new int[] {firstRow, rows.size()};
    }

    private static void requireContiguous(long passIdentifier, List<Integer> passUseIndices)
            throws RenderingOperationException {
        for (int offset = 1; offset < passUseIndices.size(); offset++) {
            if (passUseIndices.get(offset) != passUseIndices.get(offset - 1) + 1) {
                throw failure("writeRealize",
                        "pass " + passIdentifier + " has non-contiguous plan uses");
            }
        }
    }

    private static List<AttachmentConfiguration> allAttachmentsOf(PreparedRenderingScope scope) {
        List<AttachmentConfiguration> attachments = new ArrayList<>(
                scope.getAttachmentConfiguration().getColorAttachments());
        scope.getAttachmentConfiguration().getDepthStencilAttachment()
                .ifPresent(attachments::add);
        return attachments;
    }

    private static ResourceRange firstRangeOf(ResourceRequestEntry entry) {
        if (!entry.getInitialContentRanges().isEmpty()) {
            return entry.getInitialContentRanges().get(0);
        }
        ResourceDescription description = entry.getDescription();
        if (description instanceof ImageResourceDescription imageDescription) {
            boolean isDepth = imageDescription.getFormat() == CommandStreamImageFormat.D32_FLOAT
                    || imageDescription.getFormat()
                            == CommandStreamImageFormat.D24_UNORM_S8_UINT;
            return ResourceRange.createImageRange(isDepth ? 2 : 1, 0,
                    imageDescription.getMipmapLevelCount(), 0,
                    imageDescription.getArrayLayerCount());
        }
        if (description instanceof BufferResourceDescription bufferDescription) {
            return ResourceRange.createBufferRange(0L, bufferDescription.getByteSize());
        }
        throw new IllegalArgumentException("resource request needs at least one initial range");
    }

    private static int viewFormatOf(ResourceRequestEntry entry) {
        if (entry.getDescription() instanceof ImageResourceDescription imageDescription) {
            return imageDescription.getFormat().rawImageFormatValue();
        }
        return 0;
    }

    private static int viewKindOf(ResourceHandle handle) {
        return handle.getResourceKind() == ResourceKind.BUFFER
                ? RenderingProtocolCode.m_view_kind_buffer
                : RenderingProtocolCode.m_view_kind_image_two_dimensional;
    }

    private static RenderingOperationException failure(String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, operationName, detail, null));
    }

    /** Windows one planned pass owns in the sections written by this encoder. */
    private static final class PassPlanWindows {
        private int m_use_first_index;
        private int m_use_count;
        private final List<Long> m_predecessors = new ArrayList<>();
        private final List<BarriEww.Core.Rendering.Graph.SynchronizationRequirement>
                m_synchronizations = new ArrayList<>();
    }
}
