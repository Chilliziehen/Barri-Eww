package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.FormatCapabilities;
import BarriEww.Core.Rendering.Foundation.ImageAspect;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphOutputDeclaration;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PassAttachmentConfiguration;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PassSideEffect;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Graph.RenderPassNode;
import BarriEww.Core.Rendering.Graph.RenderingDescription;
import BarriEww.Core.Rendering.Graph.ResourceLifetime;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.List;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * @note ThreadSafety: Stateless; every method owns one confined arena.
 * Protocol-level golden requests of the minimal device path: one graphics clear producer over a
 * depth attachment plus an explicit READBACK output of that same depth image. The Native device test
 * consumes these bytes directly, so the encoder the Java host uses is what the GPU test runs.
 */
public final class ClearGraphProtocolFixtures {
    private static final int m_width = 16;
    private static final int m_height = 16;
    private static final long m_request_byte_capacity = 65536L;
    private static final int m_maximum_section_count = 24;
    private static final long m_clear_pass_identifier = 11L;
    private static final long m_preserve_pass_identifier = 12L;
    private static final long m_clear_depth_aspect_mask = 2L;
    private static final double[] m_clear_color = {0.25, 0.5, 0.75, 1.0};
    private static final int m_clear_command_byte_size = 48;
    private static final int m_transfer_destination_layout = 7;
    private static final ExecutionIdentity m_execution_identity =
            new ExecutionIdentity(801L, 1L, 7L, 0L);
    private static final ExecutionIdentity m_load_only_execution_identity =
            new ExecutionIdentity(802L, 1L, 8L, 0L);
    private static final long m_color_registration_token = 9001L;
    private static final long m_depth_registration_token = 9002L;

    private ClearGraphProtocolFixtures() {
    }

    /**
     * @param String[] arguments One argument: the directory that receives the fixtures
     * @throws java.io.IOException When a fixture cannot be written
     * @throws RenderingOperationException When a request cannot be encoded
     */
    public static void main(String[] arguments) throws java.io.IOException,
            RenderingOperationException {
        if (arguments.length != 1) {
            System.err.println("usage: ClearGraphProtocolFixtures <outputDirectory>");
            System.exit(2);
            return;
        }
        Path outputDirectory = Path.of(arguments[0]);
        Files.createDirectories(outputDirectory);
        Path realizeFixture = outputDirectory.resolve("ClearGraphRealizationRequestVersionOne.bin");
        Files.write(realizeFixture, buildRealizeRequest());
        System.out.println("wrote " + realizeFixture);
        Path enqueueFixture = outputDirectory.resolve("ClearGraphEnqueueRequestVersionOne.bin");
        Files.write(enqueueFixture, buildEnqueueRequest());
        System.out.println("wrote " + enqueueFixture);
        Path loadOnlyRealizeFixture =
            outputDirectory.resolve("ClearGraphLoadOnlyRealizationRequestVersionOne.bin");
        Files.write(loadOnlyRealizeFixture, buildLoadOnlyRealizeRequest());
        System.out.println("wrote " + loadOnlyRealizeFixture);
        Path loadOnlyEnqueueFixture =
            outputDirectory.resolve("ClearGraphLoadOnlyEnqueueRequestVersionOne.bin");
        Files.write(loadOnlyEnqueueFixture, buildLoadOnlyEnqueueRequest());
        System.out.println("wrote " + loadOnlyEnqueueFixture);
    }

    private static DeviceCapabilities createCapabilities() {
        return new DeviceCapabilities(1L, 0, 0b111L, 8192, 8, 1073741824L, 256L, 16L, true, true,
                true, false, false, false, Map.of(7,
                        new FormatCapabilities(7, 0b11L, 0b10, true, false)));
    }

    private static ResourceRange colorRange() {
        return ResourceRange.createImageRange(ImageAspect.COLOR.getAspectMask(), 0, 1, 0, 1);
    }

    private static ResourceRange depthRange() {
        return ResourceRange.createImageRange(ImageAspect.DEPTH.getAspectMask(), 0, 1, 0, 1);
    }

    private static ImageResourceDescription colorDescription() {
        return new ImageResourceDescription(ResourceOwnership.PERSISTENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM, m_width,
                m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE));
    }

    private static ImageResourceDescription borrowedColorDescription() {
        return new ImageResourceDescription(ResourceOwnership.BORROWED,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.R8G8B8A8_UNORM, m_width,
                m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE));
    }

    private static ImageResourceDescription borrowedDepthDescription() {
        return new ImageResourceDescription(ResourceOwnership.BORROWED,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.D32_FLOAT, m_width,
                m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE));
    }

    private static ImageResourceDescription depthDescription() {
        return new ImageResourceDescription(ResourceOwnership.PERSISTENT,
                ImageDimension.TWO_DIMENSIONAL, CommandStreamImageFormat.D32_FLOAT, m_width,
                m_height, 1, 1, 1, 1,
                Set.of(ResourceUsage.DEPTH_STENCIL_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE));
    }

    private static GraphDefinition buildDefinition(ResourceHandle colorHandle,
                                                   ResourceHandle depthHandle) {
        AttachmentConfiguration colorAttachment = new AttachmentConfiguration(0,
                ResourceReference.forLeaf(colorHandle, colorRange()), AttachmentLoadPolicy.CLEAR,
                ResourceStorePolicy.STORE, m_clear_color.clone(), WriteCoverage.FULL_RANGE, false);
        AttachmentConfiguration depthAttachment = new AttachmentConfiguration(-1,
                ResourceReference.forLeaf(depthHandle, depthRange()), AttachmentLoadPolicy.CLEAR,
                ResourceStorePolicy.STORE, new double[] {1.0, 0.0}, WriteCoverage.FULL_RANGE,
                false);
        PassAttachmentConfiguration attachments = new PassAttachmentConfiguration(
                List.of(colorAttachment), depthAttachment,
                new RenderArea(0, 0, m_width, m_height));
        /* The second pass loads what the first stored, so one execution proves content continuity
           between two batches instead of only a fresh clear. */
        List<AttachmentConfiguration> preserved = preservedAttachments(colorHandle, depthHandle);
        PassAttachmentConfiguration preservedAttachments = new PassAttachmentConfiguration(
                List.of(preserved.get(0)), preserved.get(1),
                new RenderArea(0, 0, m_width, m_height));
        List<GraphOutputDeclaration> outputs = List.of(new GraphOutputDeclaration(
                "color.readback", ResourceReference.forLeaf(colorHandle, colorRange()),
                GraphOutputKind.READBACK, ResourceUsage.HOST_READ));
        return new GraphDefinition(801L, 1L,
                List.of(new RenderPassNode(m_clear_pass_identifier, "clear",
                                new RenderingDescription(List.of(), List.of(), null, attachments),
                                PassExecutionDomain.GRAPHICS, PassSideEffect.NONE),
                        new RenderPassNode(m_preserve_pass_identifier, "preserve",
                                new RenderingDescription(List.of(), List.of(), null,
                                        preservedAttachments), PassExecutionDomain.GRAPHICS,
                                PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(), outputs, 0L);
    }

    private static List<AttachmentConfiguration> preservedAttachments(ResourceHandle colorHandle,
                                                                     ResourceHandle depthHandle) {
        AttachmentConfiguration preservedColor = new AttachmentConfiguration(0,
                ResourceReference.forLeaf(colorHandle, colorRange()), AttachmentLoadPolicy.LOAD,
                ResourceStorePolicy.STORE, new double[0], WriteCoverage.PRESERVE_UNWRITTEN, false);
        AttachmentConfiguration preservedDepth = new AttachmentConfiguration(-1,
                ResourceReference.forLeaf(depthHandle, depthRange()), AttachmentLoadPolicy.LOAD,
                ResourceStorePolicy.STORE, new double[0], WriteCoverage.PRESERVE_UNWRITTEN, false);
        return List.of(preservedColor, preservedDepth);
    }

    private static GraphDefinition buildLoadOnlyDefinition(ResourceHandle colorHandle,
                                                           ResourceHandle depthHandle) {
        List<AttachmentConfiguration> preserved = preservedAttachments(colorHandle, depthHandle);
        return new GraphDefinition(802L, 1L,
                List.of(new RenderPassNode(m_preserve_pass_identifier, "preserve",
                        new RenderingDescription(List.of(), List.of(), null,
                                new PassAttachmentConfiguration(List.of(preserved.get(0)),
                                        preserved.get(1),
                                        new RenderArea(0, 0, m_width, m_height))),
                        PassExecutionDomain.GRAPHICS, PassSideEffect.EXTERNAL_EFFECT)),
                List.of(), List.of(), List.of(),
                List.of(new GraphOutputDeclaration("color.readback",
                        ResourceReference.forLeaf(colorHandle, colorRange()),
                        GraphOutputKind.READBACK, ResourceUsage.HOST_READ)),
                0L);
    }

    /**
     * @return FramePlan Plan of a frame that only loads imported attachments
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static FramePlan buildLoadOnlyPlan() throws RenderingOperationException {
        ResourceHandle[] handles = new ResourceHandle[2];
        LogicalResourceRegistry registry = new LogicalResourceRegistry(802L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            handles[0] = transaction.create(borrowedColorDescription(), List.of(), List.of());
            handles[1] = transaction.create(borrowedDepthDescription(), List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_load_only_execution_identity);
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_load_only_execution_identity, buildLoadOnlyDefinition(handles[0], handles[1]),
                List.of(), RenderingLimits.createDevelopmentDefaults(), 1L,
                new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_load_only_execution_identity, Map.of());
        preparation.openPassEditor(m_preserve_pass_identifier)
                .finish(true, emptySelection, List.of(), 1L);
        return new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
    }

    /**
     * @return byte[] Realize request of the load-only frame (imported attachments by token)
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildLoadOnlyRealizeRequest() throws RenderingOperationException {
        FramePlan framePlan = buildLoadOnlyPlan();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeRealize(writer, 3L, m_load_only_execution_identity,
                    framePlan, buildLoadOnlyRequestBatch(framePlan));
            return copyOut(writer.finish());
        }
    }

    /**
     * @return byte[] Enqueue request of the load-only frame with the colour readback
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildLoadOnlyEnqueueRequest() throws RenderingOperationException {
        FramePlan framePlan = buildLoadOnlyPlan();
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(framePlan,
                new FrameResourceView(m_load_only_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        taskBuilder.beginSubmissionBatch(m_preserve_pass_identifier, 0, List.of());
        RenderTaskBatch taskBatch = taskBuilder.finish();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeEnqueue(writer, 4L, m_load_only_execution_identity,
                    1L, framePlan, taskBatch, buildLoadOnlyRequestBatch(framePlan).getEntries(),
                    new ReadbackDeclaration("color.readback", 0L, m_width * m_height * 4));
            return copyOut(writer.finish());
        }
    }

    private static ResourceRequestBatch buildLoadOnlyRequestBatch(FramePlan framePlan) {
        return new ResourceRequestBatch(m_load_only_execution_identity,
                List.of(new ResourceRequestEntry(handleOf(framePlan, 0), 1L, 1L,
                                borrowedColorDescription(), List.of(colorRange()), List.of(),
                                m_color_registration_token),
                        new ResourceRequestEntry(handleOf(framePlan, 1), 1L, 1L,
                                borrowedDepthDescription(), List.of(depthRange()), List.of(),
                                m_depth_registration_token)),
                List.of(), List.of());
    }

    /**
     * @return FramePlan Plan with one clear pass, one write use and one readback output
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static FramePlan buildPlan() throws RenderingOperationException {
        ResourceHandle[] handles = new ResourceHandle[2];
        LogicalResourceRegistry registry = new LogicalResourceRegistry(801L, 4);
        try (ResourceEditTransaction transaction = registry.beginEdit(1L)) {
            handles[0] = transaction.create(colorDescription(), List.of(), List.of());
            handles[1] = transaction.create(depthDescription(), List.of(), List.of());
            transaction.commit();
        }
        LogicalResourceSnapshot snapshot = registry.freeze(m_execution_identity);
        GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                m_execution_identity, buildDefinition(handles[0], handles[1]), List.of(),
                RenderingLimits.createDevelopmentDefaults(), 1L, new GraphIdentityAllocator());
        MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(m_execution_identity, Map.of());
        preparation.openPassEditor(m_clear_pass_identifier)
                .finish(true, emptySelection, List.of(), 1L);
        preparation.openPassEditor(m_preserve_pass_identifier)
                .finish(true, emptySelection, List.of(), 1L);
        return new RenderGraphCompiler().compile(preparation.freeze(snapshot),
                createCapabilities(), RenderingLimits.createDevelopmentDefaults());
    }

    private static ResourceHandle handleOf(FramePlan framePlan, int lifetimeIndex) {
        List<ResourceLifetime> lifetimes = framePlan.getResourceLifetimes();
        return lifetimes.get(lifetimeIndex).getResourceHandle();
    }

    /**
     * @param FramePlan framePlan Plan of {@link #buildPlan()}
     * @return ResourceRequestBatch Request holding the depth image
     */
    public static ResourceRequestBatch buildRequestBatch(FramePlan framePlan) {
        return new ResourceRequestBatch(m_execution_identity,
                List.of(new ResourceRequestEntry(handleOf(framePlan, 0), 1L, 1L,
                                colorDescription(), List.of(colorRange()), List.of(), 0L),
                        new ResourceRequestEntry(handleOf(framePlan, 1), 1L, 1L,
                                depthDescription(), List.of(depthRange()), List.of(), 0L)),
                List.of(), List.of());
    }

    /**
     * @param FramePlan framePlan Plan of {@link #buildPlan()}
     * @return RenderTaskBatch One graphics task that clears the depth image through a 0.2 command
     * @throws RenderingOperationException When the task batch cannot be built
     */
    public static RenderTaskBatch buildTaskBatch(FramePlan framePlan)
            throws RenderingOperationException {
        long scopeIdentifier = framePlan.getPasses().get(0).getPreparedPass()
                .getRenderingScopes().get(0).getScopeIdentifier();
        RenderTaskBuilder taskBuilder = new RenderTaskBuilder(framePlan,
                new FrameResourceView(m_execution_identity, 1L),
                RenderingLimits.createDevelopmentDefaults());
        /* The clear lives in the rendering scope, not in a command stream: the batch carries no task
           and the recorder opens/ends a dynamic rendering instance for it. `scopeIdentifier` is read
           so the intent stays visible next to the scope the plan froze. */
        if (scopeIdentifier == 0L) {
            throw new RenderingOperationException(new BarriEww.Core.Rendering.Foundation
                    .RenderingFailure(BarriEww.Core.Rendering.Foundation.RenderingErrorCode
                            .INVALID_ARGUMENT, m_execution_identity, m_clear_pass_identifier,
                            null, "fixtures", "clear pass has no rendering scope", null));
        }
        taskBuilder.beginSubmissionBatch(m_clear_pass_identifier, 0, List.of());
        taskBuilder.beginSubmissionBatch(m_preserve_pass_identifier, 1, List.of());
        return taskBuilder.finish();
    }

    /**
     * @return byte[] Encoded realize request of the clear fixture
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildRealizeRequest() throws RenderingOperationException {
        FramePlan framePlan = buildPlan();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeRealize(writer, 1L, m_execution_identity,
                    framePlan, buildRequestBatch(framePlan));
            return copyOut(writer.finish());
        }
    }

    /**
     * @return byte[] Encoded enqueue request with the clear task and the depth readback
     * @throws RenderingOperationException When the request cannot be encoded
     */
    public static byte[] buildEnqueueRequest() throws RenderingOperationException {
        FramePlan framePlan = buildPlan();
        ResourceRequestBatch requestBatch = buildRequestBatch(framePlan);
        RenderTaskBatch taskBatch = buildTaskBatch(framePlan);
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment target = arena.allocate(m_request_byte_capacity, 8L);
            RenderingRequestWriter writer = new RenderingRequestWriter(target,
                    m_maximum_section_count);
            RenderingFrameRequestEncoder.writeEnqueue(writer, 2L, m_execution_identity, 1L,
                    framePlan, taskBatch, requestBatch.getEntries(),
                    new ReadbackDeclaration("color.readback", 0L, m_width * m_height * 4));
            return copyOut(writer.finish());
        }
    }

    private static final ValueLayout.OfInt m_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(java.nio.ByteOrder.LITTLE_ENDIAN);

    private static byte[] copyOut(MemorySegment envelope) {
        byte[] envelopeBytes = new byte[(int) envelope.byteSize()];
        for (int byteIndex = 0; byteIndex < envelopeBytes.length; byteIndex++) {
            envelopeBytes[byteIndex] = envelope.get(ValueLayout.JAVA_BYTE, byteIndex);
        }
        return envelopeBytes;
    }
}
