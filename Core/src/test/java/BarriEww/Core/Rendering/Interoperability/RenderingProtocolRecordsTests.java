package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.CompletionToken;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.HazardKind;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PlannedResourceUse;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.ResourceLifetime;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.SynchronizationRequirement;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import BarriEww.Core.Rendering.Resources.CompositeResourceDescription;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for the 0.2 rendering record writers and their fixed offsets. */
class RenderingProtocolRecordsTests {

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_long_layout =
            ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_float_layout =
            ValueLayout.JAVA_FLOAT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static final ResourceHandle m_image_handle =
            new ResourceHandle(5L, 3, 9L, ResourceKind.IMAGE);
    private static final ResourceHandle m_buffer_handle =
            new ResourceHandle(6L, 1, 4L, ResourceKind.BUFFER);

    @Test
    void nestedRecordsUseFixedLayouts() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(256L, 8L);

            RenderingProtocolRecords.writeResourceHandle(target, 0L, m_image_handle);
            assertEquals(5L, target.get(m_long_layout, 0L));
            assertEquals(3, target.get(m_integer_layout, 8L));
            assertEquals(ResourceKind.IMAGE.getProtocolCode(),
                    target.get(m_integer_layout, 12L));
            assertEquals(9L, target.get(m_long_layout, 16L));
            assertEquals(0L, target.get(m_long_layout, 24L));

            RenderingProtocolRecords.writeResourceRange(target, 32L,
                    ResourceRange.createBufferRange(64L, 128L));
            assertEquals(RenderingProtocolCode.m_range_kind_buffer_bytes,
                    target.get(m_integer_layout, 32L));
            assertEquals(64L, target.get(m_long_layout, 56L));
            assertEquals(128L, target.get(m_long_layout, 64L));
            assertEquals(0, target.get(m_integer_layout, 36L));

            RenderingProtocolRecords.writeResourceRange(target, 72L,
                    ResourceRange.createImageRange(1 | 2, 2, 3, 4, 5));
            assertEquals(RenderingProtocolCode.m_range_kind_image_subresources,
                    target.get(m_integer_layout, 72L));
            assertEquals(3, target.get(m_integer_layout, 76L));
            assertEquals(2, target.get(m_integer_layout, 80L));
            assertEquals(3, target.get(m_integer_layout, 84L));
            assertEquals(4, target.get(m_integer_layout, 88L));
            assertEquals(5, target.get(m_integer_layout, 92L));
            assertEquals(0L, target.get(m_long_layout, 96L));
            assertEquals(0L, target.get(m_long_layout, 104L));

            RenderingProtocolRecords.writeCompletionToken(target, 120L,
                    new CompletionToken(2L, 7, 11L));
            assertEquals(2L, target.get(m_long_layout, 120L));
            assertEquals(7, target.get(m_integer_layout, 128L));
            assertEquals(0, target.get(m_integer_layout, 132L));
            assertEquals(11L, target.get(m_long_layout, 136L));
        }
    }

    @Test
    void plannedPassCarriesWindowsAndReservedZeroes() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(256L, 8L);
            target.fill((byte) 0x7f);
            RenderingProtocolRecords.writePlannedPass(target, 8L, 31L, 2, 5,
                    PassExecutionDomain.COMPUTE,
                    RenderingProtocolCode.m_planned_pass_flag_side_effect,
                    new RenderingProtocolRecords.IndexWindow(1, 2),
                    new RenderingProtocolRecords.IndexWindow(3, 4),
                    new RenderingProtocolRecords.IndexWindow(5, 6),
                    new RenderingProtocolRecords.IndexWindow(7, 8));

            assertEquals(31L, target.get(m_long_layout, 8L));
            assertEquals(2, target.get(m_integer_layout, 16L));
            assertEquals(RenderingProtocolCode.m_execution_domain_compute,
                    target.get(m_integer_layout, 20L));
            assertEquals(1, target.get(m_integer_layout, 24L));
            assertEquals(1, target.get(m_integer_layout, 28L));
            assertEquals(3, target.get(m_integer_layout, 32L));
            assertEquals(4, target.get(m_integer_layout, 36L));
            assertEquals(5, target.get(m_integer_layout, 40L));
            assertEquals(6, target.get(m_integer_layout, 44L));
            assertEquals(7, target.get(m_integer_layout, 48L));
            assertEquals(8, target.get(m_integer_layout, 52L));
            assertEquals(5, target.get(m_integer_layout, 56L));
            assertEquals(2, target.get(m_integer_layout, 60L));
            assertEquals(0L, target.get(m_long_layout, 64L));

            assertThrows(RenderingOperationException.class,
                    () -> RenderingProtocolRecords.writePlannedPass(target, 0L, 31L, 0, 0,
                            PassExecutionDomain.GRAPHICS, 4,
                            new RenderingProtocolRecords.IndexWindow(0, 0),
                            new RenderingProtocolRecords.IndexWindow(0, 0),
                            new RenderingProtocolRecords.IndexWindow(0, 0),
                            new RenderingProtocolRecords.IndexWindow(0, 0)));
        }
    }

    @Test
    void renderingScopeAndAttachmentUseFrozenAreaAndSlotRules() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(512L, 8L);
            RenderingProtocolRecords.writeRenderingScope(target, 0L, 31L, 41L,
                    new RenderArea(3, 4, 640, 480),
                    new RenderingProtocolRecords.IndexWindow(2, 3));
            assertEquals(31L, target.get(m_long_layout, 0L));
            assertEquals(41L, target.get(m_long_layout, 8L));
            assertEquals(3, target.get(m_integer_layout, 16L));
            assertEquals(4, target.get(m_integer_layout, 20L));
            assertEquals(640, target.get(m_integer_layout, 24L));
            assertEquals(480, target.get(m_integer_layout, 28L));
            assertEquals(2, target.get(m_integer_layout, 32L));
            assertEquals(3, target.get(m_integer_layout, 36L));
            assertEquals(0, target.get(m_integer_layout, 40L));
            assertEquals(0, target.get(m_integer_layout, 44L));

            AttachmentConfiguration colorAttachment = new AttachmentConfiguration(1,
                    ResourceReference.forLeaf(m_image_handle,
                            ResourceRange.createImageRange(1, 0, 1, 0, 1)),
                    AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                    new double[] {0.25, 0.5, 0.75, 1.0}, WriteCoverage.FULL_RANGE, false);
            RenderingProtocolRecords.writePassAttachment(target, 48L, 31L, 41L, colorAttachment);
            assertEquals(31L, target.get(m_long_layout, 48L));
            assertEquals(5L, target.get(m_long_layout, 56L));
            assertEquals(1, target.get(m_integer_layout, 92L));
            assertEquals(1, target.get(m_integer_layout, 100L));
            assertEquals(0L, target.get(m_long_layout, 80L));
            assertEquals(9L, target.get(m_long_layout, 72L));
            assertEquals(1, target.get(m_integer_layout, 128L));
            assertEquals(RenderingProtocolCode.m_attachment_load_policy_clear,
                    target.get(m_integer_layout, 132L));
            assertEquals(RenderingProtocolCode.m_store_policy_store,
                    target.get(m_integer_layout, 136L));
            assertEquals(RenderingProtocolCode.m_write_coverage_full_range,
                    target.get(m_integer_layout, 140L));
            assertEquals(0.25f, target.get(m_float_layout, 144L));
            assertEquals(0.5f, target.get(m_float_layout, 148L));
            assertEquals(0.75f, target.get(m_float_layout, 152L));
            assertEquals(1.0f, target.get(m_float_layout, 156L));
            assertEquals(41L, target.get(m_long_layout, 160L));
            assertEquals(0, target.get(m_integer_layout, 168L));
            assertEquals(0, target.get(m_integer_layout, 172L));

            AttachmentConfiguration depthAttachment = new AttachmentConfiguration(-1,
                    ResourceReference.forLeaf(m_image_handle,
                            ResourceRange.createImageRange(2, 0, 1, 0, 1)),
                    AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.DISCARD,
                    new double[] {0.5, 128.0}, WriteCoverage.NO_DEFINED_CONTENT, false);
            RenderingProtocolRecords.writePassAttachment(target, 176L, 31L, 41L,
                    depthAttachment);
            assertEquals(-1, target.get(m_integer_layout, 256L));
            assertEquals(0.5f, target.get(m_float_layout, 272L));
            assertEquals(128, target.get(m_integer_layout, 296L));
            assertEquals(RenderingProtocolCode.m_store_policy_discard,
                    target.get(m_integer_layout, 264L));

            AttachmentConfiguration readOnlyDepth = new AttachmentConfiguration(-1,
                    ResourceReference.forLeaf(m_image_handle,
                            ResourceRange.createImageRange(2, 0, 1, 0, 1)),
                    AttachmentLoadPolicy.LOAD, ResourceStorePolicy.STORE,
                    new double[0], WriteCoverage.NO_DEFINED_CONTENT, true);
            RenderingProtocolRecords.writePassAttachment(target, 304L, 31L, 41L,
                    readOnlyDepth);
            assertEquals(RenderingProtocolCode.m_attachment_flag_read_only,
                    target.get(m_integer_layout, 428L));
            assertEquals(0.0f, target.get(m_float_layout, 400L));

            AttachmentConfiguration brokenStencil = new AttachmentConfiguration(-1,
                    ResourceReference.forLeaf(m_image_handle,
                            ResourceRange.createImageRange(2, 0, 1, 0, 1)),
                    AttachmentLoadPolicy.CLEAR, ResourceStorePolicy.STORE,
                    new double[] {0.0, 1.5}, WriteCoverage.FULL_RANGE, false);
            assertThrows(IllegalArgumentException.class,
                    () -> RenderingProtocolRecords.writePassAttachment(target, 0L, 31L, 41L,
                            brokenStencil));
        }
    }

    @Test
    void plannedUseSynchronizationOutputAndLifetimeEncodeExplicitCodes() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(512L, 8L);
            PlannedResourceUse plannedUse = new PlannedResourceUse(31L, m_buffer_handle,
                    ResourceRange.createBufferRange(0L, 64L), AccessMode.READ_WRITE,
                    Set.of(ResourceUsage.SAMPLED, ResourceUsage.UNIFORM),
                    Set.of(ResourceUsage.STORAGE), InitializationAction.CLEAR,
                    WriteCoverage.FULL_RANGE, ResourceStorePolicy.STORE, List.of("test"));
            RenderingProtocolRecords.writePlannedResourceUse(target, 0L, plannedUse);
            assertEquals(31L, target.get(m_long_layout, 0L));
            assertEquals(6L, target.get(m_long_layout, 8L));
            assertEquals(RenderingProtocolCode.m_access_mode_read_write,
                    target.get(m_integer_layout, 80L));
            assertEquals(RenderingProtocolCode.m_initialization_action_clear,
                    target.get(m_integer_layout, 84L));
            assertEquals(RenderingProtocolCode.m_write_coverage_full_range,
                    target.get(m_integer_layout, 88L));
            assertEquals(RenderingProtocolCode.m_store_policy_store,
                    target.get(m_integer_layout, 92L));
            assertEquals(RenderingProtocolCode.m_usage_sampled | RenderingProtocolCode.m_usage_uniform,
                    target.get(m_long_layout, 96L));
            assertEquals(RenderingProtocolCode.m_usage_storage, target.get(m_long_layout, 104L));
            assertEquals(0L, target.get(m_long_layout, 112L));
            assertEquals(0L, target.get(m_long_layout, 120L));

            SynchronizationRequirement requirement = new SynchronizationRequirement(0L, 31L,
                    m_buffer_handle, ResourceRange.createBufferRange(0L, 64L),
                    Set.of(ResourceUsage.TRANSFER_DESTINATION),
                    Set.of(ResourceUsage.TRANSFER_SOURCE),
                    Set.of(HazardKind.READ_AFTER_WRITE, HazardKind.OUTPUT_EXIT));
            RenderingProtocolRecords.writeSynchronizationRequirement(target, 128L, requirement);
            assertEquals(0L, target.get(m_long_layout, 128L));
            assertEquals(31L, target.get(m_long_layout, 136L));
            assertEquals(RenderingProtocolCode.m_usage_transfer_destination,
                    target.get(m_long_layout, 216L));
            assertEquals(RenderingProtocolCode.m_usage_transfer_source,
                    target.get(m_long_layout, 224L));
            assertEquals(RenderingProtocolCode.m_hazard_read_after_write
                            | RenderingProtocolCode.m_hazard_output_exit,
                    target.get(m_integer_layout, 232L));
            assertEquals(0, target.get(m_integer_layout, 236L));
            assertEquals(0L, target.get(m_long_layout, 240L));
            assertEquals(0L, target.get(m_long_layout, 248L));

            GraphOutputDeclaration output = new GraphOutputDeclaration("frameColor",
                    ResourceReference.forLeaf(m_image_handle,
                            ResourceRange.createImageRange(1, 0, 1, 0, 1)),
                    GraphOutputKind.READBACK, ResourceUsage.HOST_READ);
            RenderingProtocolRecords.writeGraphOutput(target, 256L, output, 16L, 10);
            assertEquals(5L, target.get(m_long_layout, 256L));
            assertEquals(16L, target.get(m_long_layout, 328L));
            assertEquals(10, target.get(m_integer_layout, 336L));
            assertEquals(RenderingProtocolCode.m_output_kind_readback,
                    target.get(m_integer_layout, 340L));
            assertEquals((int) RenderingProtocolCode.m_usage_host_read,
                    target.get(m_integer_layout, 344L));
            assertEquals(0, target.get(m_integer_layout, 348L));
            assertThrows(RenderingOperationException.class,
                    () -> RenderingProtocolRecords.writeGraphOutput(target, 256L, output, 0L, 9));

            ResourceLifetime lifetime = new ResourceLifetime(m_image_handle, 2, 7,
                    Set.of(ResourceUsage.COLOR_ATTACHMENT), true, true);
            RenderingProtocolRecords.writeResourceLifetime(target, 352L, lifetime);
            assertEquals(2, target.get(m_integer_layout, 384L));
            assertEquals(7, target.get(m_integer_layout, 388L));
            assertEquals(RenderingProtocolCode.m_usage_color_attachment,
                    target.get(m_long_layout, 392L));
            assertEquals(RenderingProtocolCode.m_lifetime_flag_externally_owned
                            | RenderingProtocolCode.m_lifetime_flag_exported,
                    target.get(m_integer_layout, 400L));
            assertEquals(0, target.get(m_integer_layout, 404L));
            assertEquals(0L, target.get(m_long_layout, 408L));

            MemorySegment nameTarget = arena.allocate(32L, 1L);
            RenderingProtocolRecords.writeGraphOutputName(nameTarget, 4L, output);
            byte[] expectedName = "frameColor".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            for (int byteIndex = 0; byteIndex < expectedName.length; byteIndex++) {
                assertEquals(expectedName[byteIndex],
                        nameTarget.get(ValueLayout.JAVA_BYTE, 4L + byteIndex));
            }
        }
    }

    @Test
    void resourceRecordsCarryDescriptionsRangesTokensAndUploads() throws Exception {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(512L, 8L);
            ImageResourceDescription imageDescription = new ImageResourceDescription(
                    ResourceOwnership.ASSET, ImageDimension.TWO_DIMENSIONAL,
                    CommandStreamImageFormat.R8G8B8A8_UNORM, 320, 240, 1, 1, 1, 1,
                    Set.of(ResourceUsage.SAMPLED, ResourceUsage.COLOR_ATTACHMENT));
            CompletionToken producerToken = new CompletionToken(2L, 7, 11L);
            ResourceRequestEntry imageEntry = new ResourceRequestEntry(m_image_handle, 2L, 3L,
                    imageDescription,
                    List.of(ResourceRange.createImageRange(1, 0, 1, 0, 1)),
                    List.of(producerToken), 0L);
            RenderingProtocolRecords.writeResourceRequest(target, 0L, imageEntry, 4L,
                    new RenderingProtocolRecords.IndexWindow(0, 1),
                    new RenderingProtocolRecords.IndexWindow(0, 1));
            assertEquals(5L, target.get(m_long_layout, 0L));
            assertEquals(2L, target.get(m_long_layout, 32L));
            assertEquals(3L, target.get(m_long_layout, 40L));
            assertEquals(RenderingProtocolCode.m_description_kind_image,
                    target.get(m_integer_layout, 48L));
            assertEquals(ResourceOwnership.ASSET.getProtocolCode(),
                    target.get(m_integer_layout, 52L));
            assertEquals(4L, target.get(m_long_layout, 56L));
            assertEquals(0, target.get(m_integer_layout, 64L));
            assertEquals(1, target.get(m_integer_layout, 68L));
            assertEquals(0, target.get(m_integer_layout, 72L));
            assertEquals(1, target.get(m_integer_layout, 76L));
            assertEquals(0L, target.get(m_long_layout, 80L));
            assertEquals(0L, target.get(m_long_layout, 88L));

            RenderingProtocolRecords.writeImageDescription(target, 96L, imageDescription);
            assertEquals(CommandStreamImageFormat.R8G8B8A8_UNORM.rawImageFormatValue(),
                    target.get(m_integer_layout, 96L));
            assertEquals(320, target.get(m_integer_layout, 100L));
            assertEquals(240, target.get(m_integer_layout, 104L));
            assertEquals(1, target.get(m_integer_layout, 108L));
            assertEquals(1, target.get(m_integer_layout, 112L));
            assertEquals(1, target.get(m_integer_layout, 116L));
            assertEquals(1, target.get(m_integer_layout, 120L));
            assertEquals(RenderingProtocolCode.m_image_dimension_two_dimensional,
                    target.get(m_integer_layout, 124L));
            assertEquals(RenderingProtocolCode.m_usage_sampled
                            | RenderingProtocolCode.m_usage_color_attachment,
                    target.get(m_long_layout, 128L));
            assertEquals(0L, target.get(m_long_layout, 136L));
            assertEquals(0L, target.get(m_long_layout, 152L));

            BufferResourceDescription bufferDescription = new BufferResourceDescription(
                    ResourceOwnership.PERSISTENT, 4096L, 256L,
                    CommandStreamBufferMemoryKind.HOST_VISIBLE_PERSISTENT_MAPPED,
                    Set.of(ResourceUsage.TRANSFER_DESTINATION));
            RenderingProtocolRecords.writeBufferDescription(target, 176L, bufferDescription);
            assertEquals(4096L, target.get(m_long_layout, 176L));
            assertEquals(256L, target.get(m_long_layout, 184L));
            assertEquals(RenderingProtocolCode.m_usage_transfer_destination,
                    target.get(m_long_layout, 192L));
            assertEquals(CommandStreamBufferMemoryKind.HOST_VISIBLE_PERSISTENT_MAPPED
                            .rawMemoryKindValue(),
                    target.get(m_integer_layout, 200L));
            assertEquals(0, target.get(m_integer_layout, 204L));

            ResourceUpload upload = new ResourceUpload(1L, m_buffer_handle,
                    ResourceRange.createBufferRange(0L, 16L), ResourceUploadKind.HOST_WRITE,
                    new byte[16], 0L, 0L, 31L);
            RenderingProtocolRecords.writeResourceUpload(target, 208L, upload, 8L, 16L);
            assertEquals(6L, target.get(m_long_layout, 208L));
            assertEquals(RenderingProtocolCode.m_range_kind_buffer_bytes,
                    target.get(m_integer_layout, 240L));
            assertEquals(16L, target.get(m_long_layout, 272L));
            assertEquals(RenderingProtocolCode.m_upload_kind_host_write,
                    target.get(m_integer_layout, 280L));
            assertEquals(0, target.get(m_integer_layout, 284L));
            assertEquals(8L, target.get(m_long_layout, 288L));
            assertEquals(16L, target.get(m_long_layout, 296L));
            assertEquals(0L, target.get(m_long_layout, 304L));
            assertEquals(0L, target.get(m_long_layout, 312L));
            assertEquals(31L, target.get(m_long_layout, 320L));
            assertEquals(1L, target.get(m_long_layout, 328L));

            CompositeResourceDescription compositeDescription =
                    new CompositeResourceDescription(ResourceKind.MATERIAL, ResourceOwnership.ASSET);
            ResourceRequestEntry compositeEntry = new ResourceRequestEntry(
                    new ResourceHandle(5L, 3, 9L, ResourceKind.MATERIAL), 1L, 1L,
                    compositeDescription, List.of(), List.of(), 0L);
            assertThrows(RenderingOperationException.class,
                    () -> RenderingProtocolRecords.writeResourceRequest(target, 0L, compositeEntry,
                            0L, new RenderingProtocolRecords.IndexWindow(0, 0),
                            new RenderingProtocolRecords.IndexWindow(0, 0)));
            assertThrows(RenderingOperationException.class,
                    () -> RenderingProtocolRecords.writeResourceUpload(target, 208L, upload, 8L,
                            15L));
        }
    }

    @Test
    void recordWritersRejectSlicesThatCannotHoldTheRecord() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment shortTarget = arena.allocate(32L, 8L);
            RenderingOperationException capacityFailure = assertThrows(
                    RenderingOperationException.class,
                    () -> RenderingProtocolRecords.writeResourceHandle(shortTarget, 8L,
                            m_image_handle));
            assertEquals(RenderingErrorCode.BUDGET_EXCEEDED,
                    capacityFailure.getFailure().getErrorCode());
            assertThrows(IllegalArgumentException.class,
                    () -> new RenderingProtocolRecords.IndexWindow(-1, 0));
            assertThrows(IllegalArgumentException.class,
                    () -> new RenderingProtocolRecords.IndexWindow(0, -2));
        }
    }
}
