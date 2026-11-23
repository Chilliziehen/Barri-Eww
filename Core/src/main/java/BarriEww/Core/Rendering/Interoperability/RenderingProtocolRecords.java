package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRangeKind;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.ResourceLifetime;
import BarriEww.Core.Rendering.Graph.SynchronizationRequirement;
import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.BindingSlotDescription;
import BarriEww.Core.Rendering.Bindings.PipelineDescription;
import BarriEww.Core.Rendering.Bindings.SamplerDescription;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Materials.ShaderStageProgram;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Stateless; every writer borrows the target segment only for the call.
 * Encodes the 0.2 rendering request records into caller-owned section slices. Each writer lands the
 * record at an explicit byte offset, zeroes every reserved word and rejects values the protocol
 * cannot represent instead of dropping fields.
 */
public final class RenderingProtocolRecords {
    private static final int m_output_name_maximum_byte_count = 256;
    private static final long m_maximum_stencil_clear_value = 0xFFFFFFFFL;

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_float_layout =
            ValueLayout.JAVA_FLOAT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);

    private RenderingProtocolRecords() {
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceHandle resourceHandle Logical resource identity to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeResourceHandle(MemorySegment target, long byteOffset,
                                           ResourceHandle resourceHandle)
            throws RenderingOperationException {
        Objects.requireNonNull(resourceHandle, "resourceHandle");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_resource_handle_byte_size,
                "writeResourceHandle");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_handle_registry_offset,
                resourceHandle.getRegistryIdentifier());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_handle_slot_offset,
                resourceHandle.getSlotIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_handle_kind_offset,
                RenderingProtocolCode.resourceKindCode(resourceHandle.getResourceKind()));
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_handle_generation_offset,
                resourceHandle.getSlotGeneration());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_handle_reserved_offset, 0L);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceRange resourceRange Range to encode; a buffer range or an image range
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeResourceRange(MemorySegment target, long byteOffset,
                                          ResourceRange resourceRange)
            throws RenderingOperationException {
        Objects.requireNonNull(resourceRange, "resourceRange");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_resource_range_byte_size, "writeResourceRange");
        int kindCode = RenderingProtocolCode.rangeKindCode(resourceRange.getRangeKind());
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_range_kind_offset, kindCode);
        if (resourceRange.getRangeKind() == ResourceRangeKind.BUFFER_BYTE) {
            target.set(m_integer_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_resource_range_aspect_mask_offset, 0);
            target.set(m_integer_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_resource_range_base_mip_offset, 0);
            target.set(m_integer_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_resource_range_mip_count_offset, 0);
            target.set(m_integer_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_resource_range_base_layer_offset, 0);
            target.set(m_integer_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_resource_range_layer_count_offset, 0);
            target.set(m_long_layout, byteOffset
                            + RenderingProtocolRecordLayout.m_resource_range_byte_offset_offset,
                    resourceRange.getByteOffset());
            target.set(m_long_layout, byteOffset
                            + RenderingProtocolRecordLayout.m_resource_range_byte_length_offset,
                    resourceRange.getByteCount());
            return;
        }
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_range_aspect_mask_offset,
                resourceRange.getAspectMask());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_range_base_mip_offset,
                resourceRange.getBaseMipLevel());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_range_mip_count_offset,
                resourceRange.getMipLevelCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_range_base_layer_offset,
                resourceRange.getBaseArrayLayer());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_range_layer_count_offset,
                resourceRange.getArrayLayerCount());
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_range_byte_offset_offset, 0L);
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_range_byte_length_offset, 0L);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param CompletionToken completionToken Accepted submission evidence to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeCompletionToken(MemorySegment target, long byteOffset,
                                            CompletionToken completionToken)
            throws RenderingOperationException {
        Objects.requireNonNull(completionToken, "completionToken");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_completion_token_byte_size,
                "writeCompletionToken");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_completion_token_device_generation_offset,
                completionToken.getDeviceGeneration());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_completion_token_queue_identifier_offset,
                completionToken.getQueueIdentifier());
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_completion_token_reserved_offset, 0);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_completion_token_submission_sequence_offset,
                completionToken.getSubmissionSequence());
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long passIdentifier Live pass identity; positive
     * @param int stableOrderIndex Definition order; non-negative
     * @param int executionOrderIndex Topological order; non-negative
     * @param PassExecutionDomain executionDomain Logical work kind
     * @param int flags Flag bits; only side effect and retained output are defined
     * @param IndexWindow scopeWindow Slice of rendering scopes owned by this pass
     * @param IndexWindow useWindow Slice of resource uses owned by this pass
     * @param IndexWindow predecessorWindow Slice of predecessor identifiers
     * @param IndexWindow synchronizationWindow Slice of synchronization requirements
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writePlannedPass(MemorySegment target, long byteOffset, long passIdentifier,
                                        int stableOrderIndex, int executionOrderIndex,
                                        PassExecutionDomain executionDomain, int flags,
                                        IndexWindow scopeWindow, IndexWindow useWindow,
                                        IndexWindow predecessorWindow,
                                        IndexWindow synchronizationWindow)
            throws RenderingOperationException {
        if (passIdentifier <= 0L || stableOrderIndex < 0 || executionOrderIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePlannedPass",
                    "pass identity and plan orders must be positive or zero");
        }
        int definedFlags = RenderingProtocolCode.m_planned_pass_flag_side_effect
                | RenderingProtocolCode.m_planned_pass_flag_retained_output;
        if ((flags & ~definedFlags) != 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePlannedPass",
                    "unknown planned pass flag bits " + flags);
        }
        Objects.requireNonNull(scopeWindow, "scopeWindow");
        Objects.requireNonNull(useWindow, "useWindow");
        Objects.requireNonNull(predecessorWindow, "predecessorWindow");
        Objects.requireNonNull(synchronizationWindow, "synchronizationWindow");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_planned_pass_stride,
                "writePlannedPass");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_identifier_offset,
                passIdentifier);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_stable_order_index_offset,
                stableOrderIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_domain_offset,
                RenderingProtocolCode.executionDomainCode(executionDomain));
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_planned_pass_flags_offset, flags);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_first_scope_offset,
                scopeWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_scope_count_offset,
                scopeWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_first_use_offset,
                useWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_use_count_offset,
                useWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_first_predecessor_offset,
                predecessorWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_predecessor_count_offset,
                predecessorWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_planned_pass_first_synchronization_offset,
                synchronizationWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_planned_pass_synchronization_count_offset,
                synchronizationWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_pass_execution_order_index_offset,
                executionOrderIndex);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_planned_pass_reserved_offset, 1);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long passIdentifier Owning pass identity; positive
     * @param long scopeIdentifier Scope identity inside the pass; positive
     * @param RenderArea renderArea Frozen rendered rectangle; non-null
     * @param IndexWindow attachmentWindow Slice of attachments owned by this scope
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeRenderingScope(MemorySegment target, long byteOffset,
                                           long passIdentifier, long scopeIdentifier,
                                           RenderArea renderArea,
                                           IndexWindow attachmentWindow)
            throws RenderingOperationException {
        if (passIdentifier <= 0L || scopeIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRenderingScope",
                    "pass and scope identities must be positive");
        }
        Objects.requireNonNull(renderArea, "renderArea");
        Objects.requireNonNull(attachmentWindow, "attachmentWindow");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_rendering_scope_stride,
                "writeRenderingScope");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_pass_identifier_offset,
                passIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_identifier_offset,
                scopeIdentifier);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_area_x_offset,
                renderArea.getOffsetX());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_area_y_offset,
                renderArea.getOffsetY());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_area_width_offset,
                renderArea.getWidth());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_area_height_offset,
                renderArea.getHeight());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_first_attachment_offset,
                attachmentWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_rendering_scope_attachment_count_offset,
                attachmentWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_rendering_scope_flags_offset, 0);
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_rendering_scope_reserved_offset, 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long passIdentifier Owning pass identity; positive
     * @param long scopeIdentifier Owning scope identity; positive
     * @param AttachmentConfiguration attachment Slot configuration to encode
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writePassAttachment(MemorySegment target, long byteOffset,
                                           long passIdentifier, long scopeIdentifier,
                                           AttachmentConfiguration attachment)
            throws RenderingOperationException {
        if (passIdentifier <= 0L || scopeIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePassAttachment",
                    "pass and scope identities must be positive");
        }
        Objects.requireNonNull(attachment, "attachment");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_pass_attachment_stride,
                "writePassAttachment");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_pass_identifier_offset,
                passIdentifier);
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_handle_offset,
                attachment.getResourceReference().getResourceHandle());
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_range_offset,
                attachment.getResourceReference().getRange());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_slot_offset,
                attachment.getColorAttachmentSlot());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_load_policy_offset,
                RenderingProtocolCode.attachmentLoadPolicyCode(attachment.getLoadPolicy()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_store_policy_offset,
                RenderingProtocolCode.storePolicyCode(attachment.getStorePolicy()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_write_coverage_offset,
                RenderingProtocolCode.writeCoverageCode(attachment.getDrawWriteCoverage()));
        writeClearValues(target, byteOffset, attachment);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_scope_identifier_offset,
                scopeIdentifier);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pass_attachment_flags_offset,
                attachment.isReadOnly()
                        ? RenderingProtocolCode.m_attachment_flag_read_only : 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param PlannedResourceUse plannedUse Normalized use to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writePlannedResourceUse(MemorySegment target, long byteOffset,
                                               PlannedResourceUse plannedUse)
            throws RenderingOperationException {
        Objects.requireNonNull(plannedUse, "plannedUse");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_planned_resource_use_stride,
                "writePlannedResourceUse");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_pass_identifier_offset,
                plannedUse.getPassIdentifier());
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_handle_offset,
                plannedUse.getResourceHandle());
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_range_offset,
                plannedUse.getRange());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_access_mode_offset,
                plannedUse.getAccessMode().getProtocolCode());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_planned_use_initialization_action_offset,
                RenderingProtocolCode.initializationActionCode(
                        plannedUse.getInitializationAction()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_write_coverage_offset,
                RenderingProtocolCode.writeCoverageCode(plannedUse.getWriteCoverage()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_store_policy_offset,
                RenderingProtocolCode.storePolicyCode(plannedUse.getStorePolicy()));
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_read_usage_mask_offset,
                RenderingProtocolCode.usageMask(plannedUse.getReadUsages()));
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_planned_use_write_usage_mask_offset,
                RenderingProtocolCode.usageMask(plannedUse.getWriteUsages()));
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_planned_use_reserved_offset, 2);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param SynchronizationRequirement requirement Requirement to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeSynchronizationRequirement(
            MemorySegment target, long byteOffset, SynchronizationRequirement requirement)
            throws RenderingOperationException {
        Objects.requireNonNull(requirement, "requirement");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_synchronization_requirement_stride,
                "writeSynchronizationRequirement");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_source_pass_offset,
                requirement.getSourcePassIdentifier());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_destination_pass_offset,
                requirement.getDestinationPassIdentifier());
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_handle_offset,
                requirement.getResourceHandle());
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_range_offset,
                requirement.getRange());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_synchronization_source_usage_mask_offset,
                RenderingProtocolCode.usageMask(requirement.getSourceUsages()));
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_synchronization_destination_usage_mask_offset,
                RenderingProtocolCode.usageMask(requirement.getDestinationUsages()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_hazard_mask_offset,
                RenderingProtocolCode.hazardMask(requirement.getHazardKinds()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_synchronization_reserved_offset, 0);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_synchronization_reserved_offset + 4L, 2);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param GraphOutputDeclaration output Output declaration to encode
     * @param long nameBlobRelativeOffset Offset of the name inside the DATA_BYTES section
     * @param int nameByteCount Byte count of that name; must equal its UTF-8 length
     * @throws RenderingOperationException When the name or the record cannot be represented
     */
    public static void writeGraphOutput(MemorySegment target, long byteOffset,
                                        GraphOutputDeclaration output,
                                        long nameBlobRelativeOffset, int nameByteCount)
            throws RenderingOperationException {
        Objects.requireNonNull(output, "output");
        byte[] nameBytes = output.getOutputName().getBytes(StandardCharsets.UTF_8);
        if (nameBytes.length == 0 || nameBytes.length > m_output_name_maximum_byte_count
                || nameBytes.length != nameByteCount) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeGraphOutput",
                    "output name must be 1.." + m_output_name_maximum_byte_count
                            + " UTF-8 bytes and match its declared byte count");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_graph_output_stride,
                "writeGraphOutput");
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_handle_offset,
                output.getResourceReference().getResourceHandle());
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_range_offset,
                output.getResourceReference().getRange());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_name_offset,
                nameBlobRelativeOffset);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_name_byte_count_offset,
                nameByteCount);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_kind_offset,
                RenderingProtocolCode.graphOutputKindCode(output.getOutputKind()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_final_usage_offset,
                (int) RenderingProtocolCode.usageMask(output.getFinalUsage()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_graph_output_reserved_offset, 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceLifetime lifetime Lifetime to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeResourceLifetime(MemorySegment target, long byteOffset,
                                             ResourceLifetime lifetime)
            throws RenderingOperationException {
        Objects.requireNonNull(lifetime, "lifetime");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_resource_lifetime_stride,
                "writeResourceLifetime");
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_lifetime_handle_offset,
                lifetime.getResourceHandle());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_lifetime_first_index_offset,
                lifetime.getFirstExecutionOrderIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_lifetime_last_index_offset,
                lifetime.getLastExecutionOrderIndex());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_resource_lifetime_required_usage_mask_offset,
                RenderingProtocolCode.usageMask(lifetime.getRequiredUsages()));
        int flags = 0;
        if (lifetime.isExternallyOwned()) {
            flags |= RenderingProtocolCode.m_lifetime_flag_externally_owned;
        }
        if (lifetime.isExported()) {
            flags |= RenderingProtocolCode.m_lifetime_flag_exported;
        }
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_lifetime_flags_offset, flags);
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_lifetime_reserved_offset, 0);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_resource_lifetime_reserved_offset + 4L, 1);
    }

    /**
     * @param MemorySegment target Target DATA_BYTES slice
     * @param long byteOffset Offset of the name inside that slice; non-negative
     * @param GraphOutputDeclaration output Output whose name is copied
     * @throws RenderingOperationException When the name does not fit the slice
     */
    public static void writeGraphOutputName(MemorySegment target, long byteOffset,
                                            GraphOutputDeclaration output)
            throws RenderingOperationException {
        byte[] nameBytes = Objects.requireNonNull(output, "output").getOutputName()
                .getBytes(StandardCharsets.UTF_8);
        requireCapacity(target, byteOffset, nameBytes.length, "writeGraphOutputName");
        for (int byteIndex = 0; byteIndex < nameBytes.length; byteIndex++) {
            target.set(ValueLayout.JAVA_BYTE, byteOffset + byteIndex, nameBytes[byteIndex]);
        }
    }


    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceRequestEntry entry Request entry to encode
     * @param long descriptionIndex Index of its description in the image or buffer table
     * @param IndexWindow initialRangeWindow Slice of initial content ranges
     * @param IndexWindow producerCompletionWindow Slice of producer completions
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeResourceRequest(MemorySegment target, long byteOffset,
                                            ResourceRequestEntry entry, long descriptionIndex,
                                            IndexWindow initialRangeWindow,
                                            IndexWindow producerCompletionWindow)
            throws RenderingOperationException {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(initialRangeWindow, "initialRangeWindow");
        Objects.requireNonNull(producerCompletionWindow, "producerCompletionWindow");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_resource_request_stride,
                "writeResourceRequest");
        int descriptionKindCode;
        try {
            descriptionKindCode = RenderingProtocolCode.descriptionKindCode(
                    entry.getDescription());
        } catch (IllegalArgumentException unsupported) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceRequest",
                    unsupported.getMessage());
        }
        if (descriptionKindCode
                != RenderingProtocolCode.resourceKindCode(entry.getResourceHandle()
                        .getResourceKind())) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceRequest",
                    "request handle kind differs from its description kind");
        }
        if (entry.getDescriptionRevision() <= 0L || entry.getContentVersion() <= 0L
                || descriptionIndex < 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceRequest",
                    "versions must be positive and the description index non-negative");
        }
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_handle_offset,
                entry.getResourceHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_description_revision_offset,
                entry.getDescriptionRevision());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_content_version_offset,
                entry.getContentVersion());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_description_kind_offset,
                descriptionKindCode);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_ownership_offset,
                entry.getDescription().getOwnership().getProtocolCode());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_description_index_offset,
                descriptionIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_first_range_offset,
                initialRangeWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_range_count_offset,
                initialRangeWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_first_completion_offset,
                producerCompletionWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_completion_count_offset,
                producerCompletionWindow.getItemCount());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_request_external_token_offset,
                entry.getExternalRegistrationIdentifier());
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_request_reserved_offset, 0L);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ImageResourceDescription description Image description to encode
     * @throws RenderingOperationException When the record leaves the slice or a size is invalid
     */
    public static void writeImageDescription(MemorySegment target, long byteOffset,
                                             ImageResourceDescription description)
            throws RenderingOperationException {
        Objects.requireNonNull(description, "description");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_image_description_stride,
                "writeImageDescription");
        if (description.getWidth() <= 0 || description.getHeight() <= 0
                || description.getDepth() <= 0 || description.getMipmapLevelCount() <= 0
                || description.getArrayLayerCount() <= 0
                || description.getSampleCount() <= 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeImageDescription",
                    "image extents, level, layer and sample counts must be positive");
        }
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_format_offset,
                description.getFormat().rawImageFormatValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_width_offset,
                description.getWidth());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_height_offset,
                description.getHeight());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_depth_offset,
                description.getDepth());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_mip_count_offset,
                description.getMipmapLevelCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_layer_count_offset,
                description.getArrayLayerCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_sample_count_offset,
                description.getSampleCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_dimension_offset,
                RenderingProtocolCode.imageDimensionCode(description.getDimension()));
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_image_description_usage_mask_offset,
                RenderingProtocolCode.usageMask(description.getUsage()));
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_image_description_reserved_offset, 3);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param BufferResourceDescription description Buffer description to encode
     * @throws RenderingOperationException When the record leaves the slice or a size is invalid
     */
    public static void writeBufferDescription(MemorySegment target, long byteOffset,
                                              BufferResourceDescription description)
            throws RenderingOperationException {
        Objects.requireNonNull(description, "description");
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_buffer_description_stride,
                "writeBufferDescription");
        long alignment = description.getAlignment();
        if (description.getByteSize() <= 0L || alignment <= 0L
                || (alignment & (alignment - 1L)) != 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeBufferDescription",
                    "buffer byte size must be positive and the alignment a power of two");
        }
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_buffer_description_byte_size_offset,
                description.getByteSize());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_buffer_description_alignment_offset,
                alignment);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_buffer_description_usage_mask_offset,
                RenderingProtocolCode.usageMask(description.getUsage()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_buffer_description_memory_kind_offset,
                description.getMemoryKind().rawMemoryKindValue());
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_buffer_description_reserved_offset, 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceUpload upload Upload to encode
     * @param long blobRelativeOffset Offset of its bytes inside the DATA_BYTES section
     * @param long byteCount Byte count of those bytes; must equal the content length
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeResourceUpload(MemorySegment target, long byteOffset,
                                           ResourceUpload upload, long blobRelativeOffset,
                                           long byteCount)
            throws RenderingOperationException {
        Objects.requireNonNull(upload, "upload");
        int contentByteCount = upload.getContentBytes().length;
        if (blobRelativeOffset < 0L || byteCount <= 0L
                || byteCount != contentByteCount) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceUpload",
                    "upload byte count must equal its content length at a non-negative offset");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_resource_upload_stride,
                "writeResourceUpload");
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_target_handle_offset,
                upload.getTargetHandle());
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_target_range_offset,
                upload.getTargetRange());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_kind_offset,
                RenderingProtocolCode.uploadKindCode(upload.getUploadKind()));
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_upload_reserved_offset, 0);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_blob_offset_offset,
                blobRelativeOffset);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_byte_count_offset,
                byteCount);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_row_pitch_offset,
                upload.getRowPitchBytes());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_image_pitch_offset,
                upload.getImagePitchBytes());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_declared_pass_offset,
                upload.getDeclaredPassIdentifier());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_upload_identifier_offset,
                upload.getUploadIdentifier());
    }


    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long selectionIdentifier Material selection identity; positive
     * @param ResourceHandle parameterHandle Parameter buffer leaf
     * @param ResourceRange parameterRange Parameter bytes the material owns
     * @param long shaderVersion Shader content version; positive
     * @param long interfaceVersion Material interface version; positive
     * @param IndexWindow textureWindow Slice of material textures owned by this request
     * @param int bindingLayoutIndex Index of its layout in the BINDING_LAYOUTS section
     * @param int pipelineIndex Index of its pipeline in the PIPELINES section
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeMaterialRequest(MemorySegment target, long byteOffset,
                                            long selectionIdentifier,
                                            ResourceHandle parameterHandle,
                                            ResourceRange parameterRange, long shaderVersion,
                                            long interfaceVersion, IndexWindow textureWindow,
                                            int bindingLayoutIndex, int pipelineIndex)
            throws RenderingOperationException {
        Objects.requireNonNull(textureWindow, "textureWindow");
        if (selectionIdentifier <= 0L || shaderVersion <= 0L || interfaceVersion <= 0L
                || bindingLayoutIndex < 0 || pipelineIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeMaterialRequest",
                    "selection and versions must be positive and indices non-negative");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_material_request_stride, "writeMaterialRequest");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_selection_offset,
                selectionIdentifier);
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_parameter_handle_offset,
                parameterHandle);
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_parameter_range_offset,
                parameterRange);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_shader_version_offset,
                shaderVersion);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_interface_version_offset,
                interfaceVersion);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_first_texture_offset,
                textureWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_texture_count_offset,
                textureWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_binding_layout_index_offset,
                bindingLayoutIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_request_pipeline_index_offset,
                pipelineIndex);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_material_request_reserved_offset, 2);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long channelIdentifier Texture channel identity; positive
     * @param ResourceHandle textureHandle Image leaf bound to that channel
     * @param ResourceRange textureRange Subresource range of that image
     * @param int samplerIndex Index of its sampler in the SAMPLERS section
     * @param int layoutBindingNumber Binding number inside the material set
     * @param int viewKind Explicit view kind of the image
     * @param int elementIndex Element inside the binding's descriptor array
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeMaterialTexture(MemorySegment target, long byteOffset,
                                            long channelIdentifier,
                                            ResourceHandle textureHandle,
                                            ResourceRange textureRange, int samplerIndex,
                                            int layoutBindingNumber, int viewKind,
                                            int elementIndex)
            throws RenderingOperationException {
        if (channelIdentifier <= 0L || samplerIndex < 0 || layoutBindingNumber < 0
                || elementIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeMaterialTexture",
                    "channel must be positive and indices non-negative");
        }
        if (viewKind < RenderingProtocolCode.m_view_kind_buffer
                || viewKind > RenderingProtocolCode.m_view_kind_cube_array) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeMaterialTexture",
                    "unknown view kind " + viewKind);
        }
        boolean isBufferView = viewKind == RenderingProtocolCode.m_view_kind_buffer;
        boolean isBufferHandle = textureHandle.getResourceKind() == ResourceKind.BUFFER;
        if (isBufferView != isBufferHandle) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeMaterialTexture",
                    "view kind differs from the texture handle kind");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_material_texture_stride, "writeMaterialTexture");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_channel_offset,
                channelIdentifier);
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_handle_offset,
                textureHandle);
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_range_offset,
                textureRange);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_sampler_index_offset,
                samplerIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_layout_binding_offset,
                layoutBindingNumber);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_view_kind_offset,
                viewKind);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_material_texture_element_index_offset,
                elementIndex);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param SamplerDescription description Immutable sampler description to encode
     * @throws RenderingOperationException When the record leaves the slice or a level is not finite
     */
    public static void writeSampler(MemorySegment target, long byteOffset,
                                    SamplerDescription description)
            throws RenderingOperationException {
        Objects.requireNonNull(description, "description");
        float minimumLevel = description.getMinimumLevelOfDetail();
        float maximumLevel = description.getMaximumLevelOfDetail();
        float levelBias = description.getLevelOfDetailBias();
        float maximumAnisotropy = description.getMaximumAnisotropy();
        if (!Float.isFinite(minimumLevel) || !Float.isFinite(maximumLevel)
                || !Float.isFinite(levelBias) || !Float.isFinite(maximumAnisotropy)
                || minimumLevel > maximumLevel || maximumAnisotropy < 0.0f) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeSampler",
                    "sampler levels must be finite, ordered and non-negative");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_sampler_stride,
                "writeSampler");
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_min_filter_offset,
                RenderingProtocolCode.samplerFilterCode(
                        description.getMinificationFilter()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_mag_filter_offset,
                RenderingProtocolCode.samplerFilterCode(
                        description.getMagnificationFilter()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_mipmap_mode_offset,
                RenderingProtocolCode.samplerFilterCode(description.getMipmapFilter()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_address_u_offset,
                RenderingProtocolCode.samplerAddressModeCode(
                        description.getHorizontalAddress()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_address_v_offset,
                RenderingProtocolCode.samplerAddressModeCode(description.getVerticalAddress()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_address_w_offset,
                RenderingProtocolCode.samplerAddressModeCode(description.getDepthAddress()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_compare_enabled_offset,
                description.isComparisonEnabled() ? 1 : 0);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_compare_operation_offset,
                description.getComparisonOperation().rawCompareOperationValue());
        target.set(m_float_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_minimum_level_offset,
                minimumLevel);
        target.set(m_float_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_maximum_level_offset,
                maximumLevel);
        target.set(m_float_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_level_bias_offset, levelBias);
        target.set(m_float_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_maximum_anisotropy_offset,
                maximumAnisotropy);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_anisotropy_enabled_offset,
                description.isAnisotropyEnabled() ? 1 : 0);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_sampler_border_color_offset,
                RenderingProtocolCode.samplerBorderColorCode(description.getBorderColor()));
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_sampler_reserved_offset, 0L);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long layoutIdentifier Layout identity; positive
     * @param BindingLayoutDescription description Layout description to encode
     * @param IndexWindow bindingWindow Slice of its slots in the LAYOUT_BINDINGS section
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeBindingLayout(MemorySegment target, long byteOffset,
                                          long layoutIdentifier,
                                          BindingLayoutDescription description,
                                          IndexWindow bindingWindow)
            throws RenderingOperationException {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(bindingWindow, "bindingWindow");
        if (layoutIdentifier <= 0L || description.getInterfaceVersion() <= 0L
                || description.getPushConstantByteSize() < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeBindingLayout",
                    "layout identity and interface version must be positive");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_binding_layout_stride, "writeBindingLayout");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_identifier_offset,
                layoutIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_interface_version_offset,
                description.getInterfaceVersion());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_first_binding_offset,
                bindingWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_binding_count_offset,
                bindingWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_push_constant_size_offset,
                description.getPushConstantByteSize());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_binding_layout_push_constant_stage_mask_offset,
                RenderingProtocolCode.shaderStageMask(description.getPushConstantStages()));
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param BindingSlotDescription slot Slot description to encode
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeLayoutBinding(MemorySegment target, long byteOffset,
                                         BindingSlotDescription slot)
            throws RenderingOperationException {
        Objects.requireNonNull(slot, "slot");
        if (slot.getSetIndex() < 0 || slot.getBindingIndex() < 0 || slot.getElementCount() <= 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeLayoutBinding",
                    "set and binding must be non-negative and the element count positive");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_layout_binding_stride, "writeLayoutBinding");
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_set_offset,
                slot.getSetIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_binding_offset,
                slot.getBindingIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_descriptor_kind_offset,
                RenderingProtocolCode.descriptorKindCode(slot.getDescriptorKind()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_descriptor_count_offset,
                slot.getElementCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_stage_mask_offset,
                RenderingProtocolCode.shaderStageMask(slot.getVisibleStages()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_frequency_offset,
                RenderingProtocolCode.bindingFrequencyCode(slot.getFrequency()));
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_layout_binding_flags_offset,
                slot.isOptional() ? RenderingProtocolCode.m_layout_binding_flag_optional : 0);
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_layout_binding_reserved_offset, 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long pipelineIdentifier Pipeline identity; positive
     * @param int layoutIndex Index of its layout in the BINDING_LAYOUTS section
     * @param PipelineDescription description Frozen pipeline description to encode
     * @param int vertexShaderBlobIndex Blob index of the vertex program, or -1 when unused
     * @param int fragmentShaderBlobIndex Blob index of the fragment program, or -1 when unused
     * @param int computeShaderBlobIndex Blob index of the compute program, or -1 when unused
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writePipeline(MemorySegment target, long byteOffset,
                                     long pipelineIdentifier, int layoutIndex,
                                     PipelineDescription description,
                                     int vertexShaderBlobIndex, int fragmentShaderBlobIndex,
                                     int computeShaderBlobIndex)
            throws RenderingOperationException {
        Objects.requireNonNull(description, "description");
        if (pipelineIdentifier <= 0L || layoutIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePipeline",
                    "pipeline identity must be positive and the layout index non-negative");
        }
        boolean hasVertexProgram = false;
        for (ShaderStageProgram stageProgram : description.getStagePrograms()) {
            if (stageProgram.getStage() == ShaderStage.VERTEX) {
                hasVertexProgram = true;
            }
        }
        // PipelineDescription always carries attachments, so only graphics pipelines are
        // encodable today; compute pipelines need their own description type and blob set.
        if (!hasVertexProgram || computeShaderBlobIndex >= 0 || vertexShaderBlobIndex < 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePipeline",
                    "graphics pipelines need a vertex program and no compute program");
        }
        List<BarriEww.Core.CommandStream.CommandStreamImageFormat> colorFormats =
                description.getAttachments().getColorFormats();
        if (colorFormats.size() > 8) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writePipeline",
                    "a pipeline carries at most eight color formats");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_pipeline_stride,
                "writePipeline");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_identifier_offset,
                pipelineIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_shader_version_offset,
                description.getShaderContentVersion());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_layout_index_offset,
                layoutIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_kind_offset,
                RenderingProtocolCode.m_pipeline_kind_graphics);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_vertex_blob_offset,
                vertexShaderBlobIndex < 0 ? -1 : vertexShaderBlobIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_fragment_blob_offset,
                fragmentShaderBlobIndex < 0 ? -1 : fragmentShaderBlobIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_compute_blob_offset,
                computeShaderBlobIndex < 0 ? -1 : computeShaderBlobIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_topology_offset,
                description.getPrimitiveTopology().rawTopologyValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_cull_mode_offset,
                description.getRenderState().getCullMode().rawCullModeValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_front_face_offset,
                description.getRenderState().getFrontFace().rawFrontFaceValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_depth_test_offset,
                description.getRenderState().isDepthTestEnabled() ? 1 : 0);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_depth_write_offset,
                description.getRenderState().isDepthWriteEnabled() ? 1 : 0);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_depth_compare_offset,
                description.getRenderState().getDepthComparison()
                        .rawCompareOperationValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_sample_count_offset,
                description.getAttachments().getSampleCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_color_count_offset,
                colorFormats.size());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_depth_format_offset,
                description.getAttachments().getDepthFormat() == null ? 0
                        : description.getAttachments().getDepthFormat().rawImageFormatValue());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_stencil_format_offset, 0);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_dynamic_state_mask_offset,
                RenderingProtocolCode.m_dynamic_state_viewport
                        | RenderingProtocolCode.m_dynamic_state_scissor);
        int blendModeCode = RenderingProtocolCode.blendPresetCode(
                description.getBlendPreset());
        for (int slotIndex = 0; slotIndex < 8; slotIndex++) {
            boolean isUsed = slotIndex < colorFormats.size();
            target.set(m_integer_layout, byteOffset
                            + RenderingProtocolRecordLayout.m_pipeline_color_formats_offset
                            + 4L * slotIndex,
                    isUsed ? colorFormats.get(slotIndex).rawImageFormatValue() : 0);
            target.set(m_integer_layout, byteOffset
                            + RenderingProtocolRecordLayout.m_pipeline_blend_modes_offset
                            + 4L * slotIndex, isUsed ? blendModeCode : 0);
        }
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_vertex_interface_offset,
                RenderingProtocolCode.m_vertex_interface_vertex_pulling);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_pipeline_reserved_offset, 0);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_pipeline_reserved_offset + 4L, 1);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long blobRelativeOffset Word-aligned offset inside the DATA_BYTES section
     * @param long byteCount Byte count of the SPIR-V module; positive and word-aligned
     * @param long contentVersion Shader content version; positive
     * @param ShaderStage shaderStage Stage this blob implements
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeShaderBlob(MemorySegment target, long byteOffset,
                                       long blobRelativeOffset, long byteCount,
                                       long contentVersion, ShaderStage shaderStage)
            throws RenderingOperationException {
        if (blobRelativeOffset < 0L || (blobRelativeOffset & 3L) != 0L
                || byteCount <= 0L || (byteCount & 3L) != 0L || contentVersion <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeShaderBlob",
                    "shader blob offsets and sizes must be word aligned and positive");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_shader_blob_stride,
                "writeShaderBlob");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_shader_blob_blob_offset_offset,
                blobRelativeOffset);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_shader_blob_byte_count_offset,
                byteCount);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_shader_blob_content_version_offset,
                contentVersion);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_shader_blob_stage_offset,
                RenderingProtocolCode.shaderStageBit(shaderStage));
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_shader_blob_reserved_offset, 0);
    }


    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param RenderingRuntimeCreateInfo createInfo Bootstrap parameters to encode
     * @throws RenderingOperationException When the record leaves the slice
     */
    public static void writeRuntimeCreate(MemorySegment target, long byteOffset,
                                          RenderingRuntimeCreateInfo createInfo)
            throws RenderingOperationException {
        Objects.requireNonNull(createInfo, "createInfo");
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_runtime_create_stride,
                "writeRuntimeCreate");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_instance_handle_offset,
                createInfo.getInstanceHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_physical_device_offset,
                createInfo.getPhysicalDeviceHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_logical_device_offset,
                createInfo.getLogicalDeviceHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_graphics_queue_offset,
                createInfo.getGraphicsQueueHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_present_queue_offset,
                createInfo.getPresentQueueHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_surface_offset,
                createInfo.getSurfaceHandle());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_device_generation_offset,
                createInfo.getDeviceGeneration());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_create_host_owner_generation_offset,
                createInfo.getHostOwnerGeneration());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_create_graphics_queue_family_offset,
                createInfo.getGraphicsQueueFamily());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_present_queue_family_offset,
                createInfo.getPresentQueueFamily());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_worker_count_offset,
                createInfo.getWorkerCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_queue_capacity_offset,
                createInfo.getQueueCapacity());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_frames_in_flight_offset,
                createInfo.getMaximumFramesInFlight());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_api_version_offset,
                createInfo.getEnabledApplicationProgrammingInterfaceVersion());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_maximum_tasks_offset,
                createInfo.getMaximumTasksPerExecution());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_create_maximum_input_bytes_offset,
                createInfo.getMaximumInputBytes());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_create_maximum_resource_count_offset,
                createInfo.getMaximumResourceCount());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_capability_mask_offset,
                createInfo.getEnabledCapabilityMask());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_create_shutdown_timeout_offset,
                createInfo.getShutdownTimeoutNanoseconds());
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param RenderingRuntimeCreateInfo createInfo Bootstrap parameters of the same request
     * @param RenderingLimits limits Foundation limits of the same runtime
     * @throws RenderingOperationException When the budgets disagree or the record leaves the slice
     */
    public static void writeRuntimeLimits(MemorySegment target, long byteOffset,
                                          RenderingRuntimeCreateInfo createInfo,
                                          RenderingLimits limits)
            throws RenderingOperationException {
        Objects.requireNonNull(createInfo, "createInfo");
        Objects.requireNonNull(limits, "limits");
        if (!createInfo.isConsistentWith(limits)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRuntimeLimits",
                    "task, resource and in-flight budgets must be identical");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_runtime_limits_stride,
                "writeRuntimeLimits");
        long[] limitValues = {
                limits.getMaximumPassCount(),
                limits.getMaximumResourceCount(),
                limits.getMaximumResourceAccessCount(),
                limits.getMaximumResourcePartitionCount(),
                limits.getMaximumTaskCount(),
                limits.getMaximumUploadByteCount(),
                limits.getMaximumCommandByteCount(),
                limits.getMaximumInFlightExecutionCount(),
                limits.getMaximumReplanAttemptCount(),
                limits.getMaximumHistoryVersionCount(),
                limits.getMaximumAssetDependencyDepth(),
                limits.getMaximumRetiredByteCount()};
        for (int limitIndex = 0; limitIndex < limitValues.length; limitIndex++) {
            if (limitValues[limitIndex] <= 0L) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRuntimeLimits",
                        "every runtime limit must be positive");
            }
            target.set(m_long_layout, byteOffset
                    + RenderingProtocolRecordLayout.m_runtime_limits_first_offset
                    + 8L * limitIndex, limitValues[limitIndex]);
        }
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_limits_maximum_receipt_count_offset,
                createInfo.getMaximumReceiptCount());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_runtime_limits_maximum_descriptor_count_offset,
                createInfo.getMaximumDescriptorCount());
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_runtime_limits_maximum_barrier_count_offset,
                createInfo.getMaximumBarrierCount());
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_runtime_limits_reserved_offset, 0L);
    }


    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long taskIdentifier Task identity; positive
     * @param long passIdentifier Owning pass identity; positive
     * @param long batchIdentifier Submission batch identity; positive
     * @param long executionOrderKey Execution order key of the task
     * @param long scopeIdentifier Rendering scope identity, or zero for a non-scoped task
     * @param int commandStreamIndex Index into COMMAND_STREAMS, or -1 when unused
     * @param int taskKind Explicit task kind
     * @param IndexWindow useWindow Slice of USE_INDICES
     * @param IndexWindow dependencyWindow Slice of IDENTIFIERS for recording dependencies
     * @param int flags Flag word; only zero is defined
     * @param IndexWindow uploadWindow Slice of IDENTIFIERS for uploads
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeRenderTask(MemorySegment target, long byteOffset, long taskIdentifier,
                                       long passIdentifier, long batchIdentifier,
                                       long executionOrderKey, long scopeIdentifier,
                                       int commandStreamIndex, int taskKind,
                                       IndexWindow useWindow, IndexWindow dependencyWindow,
                                       int flags, IndexWindow uploadWindow)
            throws RenderingOperationException {
        Objects.requireNonNull(useWindow, "useWindow");
        Objects.requireNonNull(dependencyWindow, "dependencyWindow");
        Objects.requireNonNull(uploadWindow, "uploadWindow");
        if (taskIdentifier <= 0L || passIdentifier <= 0L || batchIdentifier <= 0L
                || scopeIdentifier < 0L || flags != 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRenderTask",
                    "task, pass and batch identities must be positive and flags zero");
        }
        if (taskKind < RenderingProtocolCode.m_task_kind_graphics
                || taskKind > RenderingProtocolCode.m_task_kind_upload) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRenderTask",
                    "unknown task kind " + taskKind);
        }
        boolean isUpload = taskKind == RenderingProtocolCode.m_task_kind_upload;
        if (isUpload) {
            if (scopeIdentifier != 0L || commandStreamIndex != -1
                    || uploadWindow.getItemCount() == 0) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRenderTask",
                        "upload tasks carry no scope or stream and at least one upload");
            }
        } else if (commandStreamIndex < 0 || uploadWindow.getItemCount() != 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeRenderTask",
                    "non-upload tasks need a command stream and no uploads");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_render_task_stride,
                "writeRenderTask");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_identifier_offset,
                taskIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_pass_identifier_offset,
                passIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_batch_identifier_offset,
                batchIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_execution_order_key_offset,
                executionOrderKey);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_scope_identifier_offset,
                scopeIdentifier);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_command_stream_index_offset,
                commandStreamIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_kind_offset, taskKind);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_first_use_offset,
                useWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_use_count_offset,
                useWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_first_dependency_offset,
                dependencyWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_dependency_count_offset,
                dependencyWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_flags_offset, flags);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_first_upload_offset,
                uploadWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_render_task_upload_count_offset,
                uploadWindow.getItemCount());
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_render_task_reserved_offset, 2);
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_render_task_reserved_offset + 16L, 0);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long batchIdentifier Batch identity; positive
     * @param long passIdentifier Owning pass identity; positive
     * @param int stableOrderIndex Stable submission order; non-negative
     * @param IndexWindow taskWindow Slice of RENDER_TASKS owned by this batch
     * @param IndexWindow predecessorWindow Slice of IDENTIFIERS naming predecessor batches
     * @param IndexWindow useWindow Slice of USE_INDICES
     * @param int flags Flag word; only zero is defined
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeSubmissionBatch(MemorySegment target, long byteOffset,
                                            long batchIdentifier, long passIdentifier,
                                            int stableOrderIndex, IndexWindow taskWindow,
                                            IndexWindow predecessorWindow, IndexWindow useWindow,
                                            int flags)
            throws RenderingOperationException {
        Objects.requireNonNull(taskWindow, "taskWindow");
        Objects.requireNonNull(predecessorWindow, "predecessorWindow");
        Objects.requireNonNull(useWindow, "useWindow");
        if (batchIdentifier <= 0L || passIdentifier <= 0L || stableOrderIndex < 0 || flags != 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeSubmissionBatch",
                    "batch and pass identities must be positive and flags zero");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_submission_batch_stride, "writeSubmissionBatch");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_identifier_offset,
                batchIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_pass_identifier_offset,
                passIdentifier);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_submission_batch_stable_order_index_offset,
                stableOrderIndex);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_first_task_offset,
                taskWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_task_count_offset,
                taskWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_submission_batch_first_predecessor_offset,
                predecessorWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_predecessor_count_offset,
                predecessorWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_first_use_offset,
                useWindow.getFirstIndex());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_use_count_offset,
                useWindow.getItemCount());
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_submission_batch_flags_offset, flags);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_submission_batch_reserved_offset, 2);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long predecessorTicketToken Token of the earlier accepted ticket; positive
     * @param long predecessorBatchIdentifier Predecessor batch identity; positive
     * @param long dependentBatchIdentifier Dependent batch identity; positive
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeExecutionDependency(MemorySegment target, long byteOffset,
                                                long predecessorTicketToken,
                                                long predecessorBatchIdentifier,
                                                long dependentBatchIdentifier)
            throws RenderingOperationException {
        if (predecessorTicketToken <= 0L || predecessorBatchIdentifier <= 0L
                || dependentBatchIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeExecutionDependency",
                    "dependency identities must be positive");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_execution_dependency_stride,
                "writeExecutionDependency");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_execution_dependency_ticket_offset,
                predecessorTicketToken);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_execution_dependency_predecessor_batch_offset,
                predecessorBatchIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout
                                .m_execution_dependency_dependent_batch_offset,
                dependentBatchIdentifier);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long commandBlobRelativeOffset Offset inside the COMMAND_BYTES section
     * @param long byteCount Byte count of the stream; positive
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeCommandStream(MemorySegment target, long byteOffset,
                                          long commandBlobRelativeOffset, long byteCount)
            throws RenderingOperationException {
        if (commandBlobRelativeOffset < 0L || byteCount <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeCommandStream",
                    "command blob offset must be non-negative and its size positive");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_command_stream_stride,
                "writeCommandStream");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_command_stream_blob_offset_offset,
                commandBlobRelativeOffset);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_command_stream_byte_count_offset,
                byteCount);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param ResourceHandle resourceHandle Table entry handle
     * @param ResourceRange resourceRange Range bound to that slot
     * @param int viewFormat Neutral view format code, or zero for a non-image view
     * @param int viewKind Explicit view kind
     * @param long tableEntryIdentifier Table entry identity; positive
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeResourceSlot(MemorySegment target, long byteOffset,
                                          ResourceHandle resourceHandle,
                                          ResourceRange resourceRange, int viewFormat,
                                          int viewKind, long tableEntryIdentifier)
            throws RenderingOperationException {
        Objects.requireNonNull(resourceHandle, "resourceHandle");
        Objects.requireNonNull(resourceRange, "resourceRange");
        if (viewKind < RenderingProtocolCode.m_view_kind_buffer
                || viewKind > RenderingProtocolCode.m_view_kind_cube_array) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceSlot",
                    "unknown view kind " + viewKind);
        }
        boolean isBufferView = viewKind == RenderingProtocolCode.m_view_kind_buffer;
        boolean isBufferHandle = resourceHandle.getResourceKind() == ResourceKind.BUFFER;
        if (isBufferView != isBufferHandle) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceSlot",
                    "view kind differs from the handle kind");
        }
        if (viewFormat < 0 || viewFormat > 7 || tableEntryIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeResourceSlot",
                    "view format or table entry identity is outside its domain");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_resource_slot_stride,
                "writeResourceSlot");
        writeResourceHandle(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_slot_handle_offset,
                resourceHandle);
        writeResourceRange(target, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_slot_range_offset,
                resourceRange);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_slot_view_format_offset,
                viewFormat);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_slot_view_kind_offset,
                viewKind);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_resource_slot_table_entry_offset,
                tableEntryIdentifier);
        target.set(m_long_layout, byteOffset
                + RenderingProtocolRecordLayout.m_resource_slot_reserved_offset, 0L);
    }

    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long selectionIdentifier Selection identity; positive
     * @param long planIdentifier Plan identity; positive
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeSlotSelection(MemorySegment target, long byteOffset,
                                           long selectionIdentifier, long planIdentifier)
            throws RenderingOperationException {
        if (selectionIdentifier <= 0L || planIdentifier <= 0L) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeSlotSelection",
                    "slot selection and plan identities must be positive");
        }
        requireCapacity(target, byteOffset, RenderingProtocolRecordLayout.m_binding_slot_stride,
                "writeSlotSelection");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_slot_selection_identifier_offset,
                selectionIdentifier);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_slot_plan_identifier_offset,
                planIdentifier);
    }


    /**
     * @param MemorySegment target Target section slice
     * @param long byteOffset Offset of the record inside that slice; non-negative
     * @param long outputNameBlobRelativeOffset Offset of the output name inside DATA_BYTES
     * @param int outputNameByteCount Byte count of that name; 1..256
     * @param long readbackByteOffset Offset inside the declared output range
     * @param int readbackByteCount Bytes to read back; positive
     * @throws RenderingOperationException When the record leaves the slice or a field is invalid
     */
    public static void writeReadbackRequest(MemorySegment target, long byteOffset,
                                            long outputNameBlobRelativeOffset,
                                            int outputNameByteCount, long readbackByteOffset,
                                            int readbackByteCount)
            throws RenderingOperationException {
        if (outputNameBlobRelativeOffset < 0L || outputNameByteCount <= 0
                || outputNameByteCount > m_output_name_maximum_byte_count
                || readbackByteOffset < 0L || readbackByteCount <= 0) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, "writeReadbackRequest",
                    "output name and readback byte ranges must be bounded and non-empty");
        }
        requireCapacity(target, byteOffset,
                RenderingProtocolRecordLayout.m_readback_request_stride, "writeReadbackRequest");
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_name_offset_offset,
                outputNameBlobRelativeOffset);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_name_byte_count_offset,
                outputNameByteCount);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_name_reserved_offset, 0);
        target.set(m_long_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_byte_offset_offset,
                readbackByteOffset);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_byte_count_offset,
                readbackByteCount);
        target.set(m_integer_layout, byteOffset
                        + RenderingProtocolRecordLayout.m_readback_request_reserved_offset, 0);
        writeZeroLongs(target, byteOffset
                + RenderingProtocolRecordLayout.m_readback_request_reserved_offset + 4L, 2);
    }

    private static void writeClearValues(MemorySegment target, long byteOffset,
                                         AttachmentConfiguration attachment) {
        double[] clearValues = attachment.getClearValues();
        float redValue = 0.0f;
        float greenValue = 0.0f;
        float blueValue = 0.0f;
        float alphaValue = 0.0f;
        long stencilValue = 0L;
        if (attachment.isDepthStencilSlot() && clearValues.length == 2) {
            redValue = (float) clearValues[0];
            stencilValue = toStencilWord(clearValues);
        } else if (!attachment.isDepthStencilSlot() && clearValues.length == 4) {
            redValue = (float) clearValues[0];
            greenValue = (float) clearValues[1];
            blueValue = (float) clearValues[2];
            alphaValue = (float) clearValues[3];
        }
        long clearOffset = byteOffset
                + RenderingProtocolRecordLayout.m_pass_attachment_clear_values_offset;
        target.set(m_float_layout, clearOffset, redValue);
        target.set(m_float_layout, clearOffset + 4L, greenValue);
        target.set(m_float_layout, clearOffset + 8L, blueValue);
        target.set(m_float_layout, clearOffset + 12L, alphaValue);
        target.set(m_integer_layout, byteOffset
                + RenderingProtocolRecordLayout.m_pass_attachment_clear_stencil_offset,
                (int) stencilValue);
    }

    private static long toStencilWord(double[] clearValues) {
        if (clearValues.length != 2) {
            return 0L;
        }
        double stencilValue = clearValues[1];
        long roundedStencil = Math.round(stencilValue);
        if (Math.abs(stencilValue - roundedStencil) > 0.0
                || roundedStencil < 0L || roundedStencil > m_maximum_stencil_clear_value) {
            throw new IllegalArgumentException(
                    "Stencil clear value must be an unsigned 32-bit integer: " + stencilValue);
        }
        return roundedStencil;
    }

    private static void writeZeroLongs(MemorySegment target, long byteOffset, int longCount) {
        for (int wordIndex = 0; wordIndex < longCount; wordIndex++) {
            target.set(m_long_layout, byteOffset + 8L * wordIndex, 0L);
        }
    }

    private static void requireCapacity(MemorySegment target, long byteOffset, long byteCount,
                                        String operationName) throws RenderingOperationException {
        Objects.requireNonNull(target, "target");
        if (byteOffset < 0L || byteCount < 0L || byteOffset > target.byteSize()
                || byteCount > target.byteSize() - byteOffset) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, operationName,
                    "record does not fit the target slice");
        }
    }

    private static RenderingOperationException failure(RenderingErrorCode errorCode,
                                                       String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode, null, 0L, null,
                operationName, detail, null));
    }

    /**
     * @note ThreadSafety: Immutable value; safe to share across threads.
     * Contiguous window inside a section of the same request: a first index and an item count.
     */
    public static final class IndexWindow {
        private final int m_first_index;
        private final int m_item_count;

        /**
         * @param int firstIndex First index inside the referenced section; non-negative
         * @param int itemCount Number of items in the window; non-negative
         * @throws IllegalArgumentException When a field is negative
         */
        public IndexWindow(int firstIndex, int itemCount) {
            if (firstIndex < 0 || itemCount < 0) {
                throw new IllegalArgumentException(
                        "Window indices must not be negative: first=" + firstIndex
                                + ", count=" + itemCount);
            }
            m_first_index = firstIndex;
            m_item_count = itemCount;
        }

        /**
         * @return int First index inside the referenced section
         */
        public int getFirstIndex() {
            return m_first_index;
        }

        /**
         * @return int Number of items in the window
         */
        public int getItemCount() {
            return m_item_count;
        }

        /**
         * @return int Exclusive end index of the window
         */
        public int getEndIndex() {
            return m_first_index + m_item_count;
        }
    }
}
