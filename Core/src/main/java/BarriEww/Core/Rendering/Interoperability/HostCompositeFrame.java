package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
import BarriEww.Core.Rendering.Materials.MaterialSelectionSnapshot;
import BarriEww.Core.Rendering.Resources.FrameResourceView;
import BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind;
import BarriEww.Core.Rendering.Resources.BufferResourceDescription;
import java.util.ArrayList;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ImageResourceDescription;
import BarriEww.Core.Rendering.Resources.LogicalResourceRegistry;
import BarriEww.Core.Rendering.Resources.LogicalResourceSnapshot;
import BarriEww.Core.Rendering.Resources.ResourceEditTransaction;
import BarriEww.Core.Rendering.Resources.ResourceOwnership;
import BarriEww.Core.Rendering.Resources.ResourceRequestBatch;
import BarriEww.Core.Rendering.Resources.ResourceRequestEntry;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import BarriEww.Core.Rendering.Scene.CopyDrawer;
import BarriEww.Core.Rendering.Scene.RenderingGraphFactory;
import BarriEww.Core.Rendering.Scene.SampledCompositeDrawer;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: One instance describes one frame of two host images; build it on the thread
 * that owns the runtime and execute it once.
 * Composite frame over host-owned images, so the host keeps its own rendered content while the
 * engine still presents the surface. {@link CompositeMode#COPY} copies the source into the
 * presentation image under one COPY task; {@link CompositeMode#SAMPLE} draws a full-screen triangle
 * that samples the source into the presentation image under one GRAPHICS task, which lets the
 * material reorder channels for a surface whose format differs from the host's. Both images are
 * BORROWED under their own registration tokens; nothing is read back.
 */
public final class HostCompositeFrame {
    /** How the source reaches the presentation image. */
    public enum CompositeMode {
        /** Whole-image copy; only correct when both images share a byte order. */
        COPY,
        /** Full-screen sampled draw through the built-in composite material. */
        SAMPLE
    }

    /** Clear colour the sampled mode starts its colour scope from. */
    public static final double[] m_sampled_clear_color = {0.0, 0.0, 0.0, 1.0};

    private final ResourceHandle m_source_handle;
    private final ResourceHandle m_destination_handle;
    private final long m_source_registration_token;
    private final long m_destination_registration_token;
    private final FramePlan m_frame_plan;
    private final ResourceRequestBatch m_request_batch;
    private final RenderTaskBatch m_task_batch;
    private final MaterialsEncodingFixtures m_material_fixtures;

    private HostCompositeFrame(ResourceHandle sourceHandle, ResourceHandle destinationHandle,
                               long sourceRegistrationToken, long destinationRegistrationToken,
                               FramePlan framePlan, ResourceRequestBatch requestBatch,
                               RenderTaskBatch taskBatch,
                               MaterialsEncodingFixtures materialFixtures) {
        m_source_handle = sourceHandle;
        m_destination_handle = destinationHandle;
        m_source_registration_token = sourceRegistrationToken;
        m_destination_registration_token = destinationRegistrationToken;
        m_frame_plan = framePlan;
        m_request_batch = requestBatch;
        m_task_batch = taskBatch;
        m_material_fixtures = materialFixtures;
    }

    /**
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of the definition
     * @param ExecutionIdentity executionIdentity Execution this frame belongs to
     * @param CommandStreamImageFormat imageFormat Shared format of both images
     * @param int width Copied width in texels
     * @param int height Copied height in texels
     * @param String presentationOutputName Name of the single presentation output
     * @param long sourceRegistrationToken Registration token of the copied-from image
     * @param long destinationRegistrationToken Registration token of the copied-into image
     * @param DeviceCapabilities capabilities Capabilities of the attached device
     * @param RenderingLimits limits Budgets of the execution
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return HostCompositeFrame Prepared frame, ready to execute
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static HostCompositeFrame prepare(long graphIdentifier, long definitionRevision,
                                             ExecutionIdentity executionIdentity,
                                             CommandStreamImageFormat imageFormat, int width,
                                             int height, String presentationOutputName,
                                             long sourceRegistrationToken,
                                             long destinationRegistrationToken,
                                             DeviceCapabilities capabilities,
                                             RenderingLimits limits, long frameTableIdentifier)
            throws RenderingOperationException {
        return prepare(graphIdentifier, definitionRevision, executionIdentity, imageFormat,
                width, height, presentationOutputName, sourceRegistrationToken,
                destinationRegistrationToken, 0L, CompositeMode.COPY, imageFormat, capabilities,
                limits, frameTableIdentifier);
    }

    /**
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of the definition
     * @param ExecutionIdentity executionIdentity Execution this frame belongs to
     * @param CommandStreamImageFormat imageFormat Shared format of both images
     * @param int width Copied width in texels
     * @param int height Copied height in texels
     * @param String presentationOutputName Name of the single presentation output
     * @param long sourceRegistrationToken Registration token of the copied-from image
     * @param long destinationRegistrationToken Registration token of the copied-into image
     * @param long parameterRegistrationToken Registration token of the material parameter buffer,
     *        or zero when the frame carries no material
     * @param DeviceCapabilities capabilities Capabilities of the attached device
     * @param RenderingLimits limits Budgets of the execution
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return HostCompositeFrame Prepared frame, ready to execute
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static HostCompositeFrame prepare(long graphIdentifier, long definitionRevision,
                                             ExecutionIdentity executionIdentity,
                                             CommandStreamImageFormat imageFormat, int width,
                                             int height, String presentationOutputName,
                                             long sourceRegistrationToken,
                                             long destinationRegistrationToken,
                                             long parameterRegistrationToken,
                                             DeviceCapabilities capabilities,
                                             RenderingLimits limits, long frameTableIdentifier)
            throws RenderingOperationException {
        return prepare(graphIdentifier, definitionRevision, executionIdentity, imageFormat,
                width, height, presentationOutputName, sourceRegistrationToken,
                destinationRegistrationToken, parameterRegistrationToken, CompositeMode.COPY,
                imageFormat, capabilities, limits, frameTableIdentifier);
    }

    /**
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of the definition
     * @param ExecutionIdentity executionIdentity Execution this frame belongs to
     * @param CommandStreamImageFormat imageFormat Shared format of both images
     * @param int width Composite width in texels
     * @param int height Composite height in texels
     * @param String presentationOutputName Name of the single presentation output
     * @param long sourceRegistrationToken Registration token of the source image
     * @param long destinationRegistrationToken Registration token of the presentation image
     * @param long parameterRegistrationToken Registration token of the material parameter buffer,
     *        or zero when the frame carries no material
     * @param CompositeMode mode How the source reaches the presentation image
     * @param CommandStreamImageFormat sourceFormat Format of the source image; the sampled mode
     *        may read a format that differs from the presentation image's
     * @param DeviceCapabilities capabilities Capabilities of the attached device
     * @param RenderingLimits limits Budgets of the execution
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return HostCompositeFrame Prepared frame, ready to execute
     * @throws RenderingOperationException When the definition, preparation or compile fails, or
     *         the sampled mode is asked for without a material
     */
    public static HostCompositeFrame prepare(long graphIdentifier, long definitionRevision,
                                             ExecutionIdentity executionIdentity,
                                             CommandStreamImageFormat imageFormat, int width,
                                             int height, String presentationOutputName,
                                             long sourceRegistrationToken,
                                             long destinationRegistrationToken,
                                             long parameterRegistrationToken,
                                             CompositeMode mode,
                                             CommandStreamImageFormat sourceFormat,
                                             DeviceCapabilities capabilities,
                                             RenderingLimits limits, long frameTableIdentifier)
            throws RenderingOperationException {
        Objects.requireNonNull(executionIdentity, "executionIdentity");
        Objects.requireNonNull(imageFormat, "imageFormat");
        Objects.requireNonNull(sourceFormat, "sourceFormat");
        Objects.requireNonNull(presentationOutputName, "presentationOutputName");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(capabilities, "capabilities");
        Objects.requireNonNull(limits, "limits");
        if (sourceRegistrationToken <= 0L || destinationRegistrationToken <= 0L) {
            throw failure("prepare", "both registration tokens must be positive", null);
        }
        if (sourceRegistrationToken == destinationRegistrationToken) {
            throw failure("prepare", "the two images need distinct registration tokens", null);
        }
        final boolean isSampled = mode == CompositeMode.SAMPLE;
        if (isSampled && parameterRegistrationToken <= 0L) {
            throw failure("prepare", "the sampled mode needs the material parameter buffer", null);
        }
        if (!isSampled && sourceFormat != imageFormat) {
            throw failure("prepare", "a copy needs both images in one format", null);
        }
        final ResourceUsage sourceUsage = isSampled ? ResourceUsage.SAMPLED
                : ResourceUsage.TRANSFER_SOURCE;
        final ResourceUsage destinationUsage = isSampled ? ResourceUsage.COLOR_ATTACHMENT
                : ResourceUsage.TRANSFER_DESTINATION;
        final ImageResourceDescription sourceDescription = new ImageResourceDescription(
                ResourceOwnership.BORROWED, ImageDimension.TWO_DIMENSIONAL, sourceFormat, width,
                height, 1, 1, 1, 1, Set.of(sourceUsage));
        final ImageResourceDescription destinationDescription = new ImageResourceDescription(
                ResourceOwnership.BORROWED, ImageDimension.TWO_DIMENSIONAL, imageFormat, width,
                height, 1, 1, 1, 1, Set.of(destinationUsage));
        final ResourceRange sourceRange = sourceDescription.getWholeRange();
        final ResourceRange destinationRange = destinationDescription.getWholeRange();
        final LogicalResourceRegistry registry = new LogicalResourceRegistry(graphIdentifier, 4);
        final ResourceHandle sourceHandle;
        final ResourceHandle destinationHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(definitionRevision)) {
            sourceHandle = transaction.create(sourceDescription, List.of(), List.of(sourceRange));
            destinationHandle = transaction.create(destinationDescription, List.of(),
                    List.of(destinationRange));
            transaction.commit();
        }
        final LogicalResourceSnapshot snapshot = registry.freeze(executionIdentity);
        final GraphIdentityAllocator identityAllocator = new GraphIdentityAllocator();
        final GraphDefinition definition = isSampled
                ? RenderingGraphFactory.createSampledCompositeGraph(graphIdentifier,
                        definitionRevision, sourceHandle, sourceRange, destinationHandle,
                        destinationRange, width, height, m_sampled_clear_color.clone(),
                        presentationOutputName, identityAllocator)
                : RenderingGraphFactory.createCompositeGraph(graphIdentifier, definitionRevision,
                        sourceHandle, sourceRange, destinationHandle, destinationRange, width,
                        height, presentationOutputName, identityAllocator);
        final GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                executionIdentity, definition, List.of(), limits, definitionRevision,
                new GraphIdentityAllocator());
        final long compositePassIdentifier = definition.getPassNodes().get(0).getPassIdentifier();
        preparation.openPassEditor(compositePassIdentifier)
                .finish(true, new MaterialSelectionSnapshot(executionIdentity, Map.of()),
                        List.of(), 1L);
        final FramePlan framePlan = new RenderGraphCompiler().compile(
                preparation.freeze(snapshot), capabilities, limits);

        final List<ResourceRequestEntry> requestEntries = new ArrayList<>();
        requestEntries.add(new ResourceRequestEntry(sourceHandle, definitionRevision,
                definitionRevision, sourceDescription, List.of(sourceRange), List.of(),
                sourceRegistrationToken));
        requestEntries.add(new ResourceRequestEntry(destinationHandle, definitionRevision,
                definitionRevision, destinationDescription, List.of(destinationRange), List.of(),
                destinationRegistrationToken));
        MaterialsEncodingFixtures materialFixtures = null;
        if (parameterRegistrationToken > 0L) {
            /* The parameter buffer is engine data, not host data: it is declared PERSISTENT so the
               runtime allocates and reuses it, because the host cannot hand out a Vulkan buffer. */
            materialFixtures = isSampled
                    ? MaterialsEncodingFixtures.builtin(sourceHandle, imageFormat.rawImageFormatValue())
                    : MaterialsEncodingFixtures.builtin();
            final BufferResourceDescription parameterDescription = new BufferResourceDescription(
                    ResourceOwnership.PERSISTENT, MaterialsEncodingFixtures.m_parameter_byte_size, 4L,
                    CommandStreamBufferMemoryKind.DEVICE_LOCAL, Set.of(ResourceUsage.UNIFORM));
            final ResourceRange parameterRange = parameterDescription.getWholeRange();
            requestEntries.add(new ResourceRequestEntry(materialFixtures.parameterBufferHandle(),
                    definitionRevision, definitionRevision, parameterDescription,
                    List.of(parameterRange), List.of(), 0L));
        }
        final ResourceRequestBatch requestBatch = new ResourceRequestBatch(executionIdentity,
                requestEntries, List.of(), List.of());
        final RenderTaskBuilder taskBuilder = new RenderTaskBuilder(framePlan,
                new FrameResourceView(executionIdentity, frameTableIdentifier), limits);
        final PlannedPass compositePass = framePlan.getPasses().get(0);
        final long batchIdentifier = taskBuilder.beginSubmissionBatch(
                compositePass.getPassIdentifier(), compositePass.getStableOrderIndex(), List.of());
        if (isSampled) {
            /* Batch slot 0 is the material's only pipeline and binding slot. */
            new SampledCompositeDrawer(0, 0, width, height).appendSampledTask(framePlan,
                    compositePass.getPassIdentifier(), batchIdentifier,
                    compositePass.getStableOrderIndex(), List.of(), taskBuilder);
        } else {
            new CopyDrawer(0, 1, width, height).appendCopyTask(framePlan,
                    compositePass.getPassIdentifier(), batchIdentifier,
                    compositePass.getStableOrderIndex(), List.of(), taskBuilder);
        }
        final RenderTaskBatch taskBatch = taskBuilder.finish();
        return new HostCompositeFrame(sourceHandle, destinationHandle, sourceRegistrationToken,
                destinationRegistrationToken, framePlan, requestBatch, taskBatch,
                materialFixtures);
    }

    /**
     * @param RenderingFrameExecutor executor Executor of the runtime that owns this frame
     * @return FrameExecutionOutcome Completed frame with no readback bytes
     * @throws RenderingOperationException When realization, recording, submission or execution fails
     */
    public FrameExecutionOutcome execute(RenderingFrameExecutor executor)
            throws RenderingOperationException {
        Objects.requireNonNull(executor, "executor");
        return executor.execute(m_frame_plan, m_request_batch, m_task_batch, null,
                m_material_fixtures);
    }

    /**
     * @return ResourceHandle Logical handle of the copied-from image
     */
    public ResourceHandle getSourceHandle() {
        return m_source_handle;
    }

    /**
     * @return ResourceHandle Logical handle of the copied-into image
     */
    public ResourceHandle getDestinationHandle() {
        return m_destination_handle;
    }

    /**
     * @return long Registration token of the copied-from image
     */
    public long getSourceRegistrationToken() {
        return m_source_registration_token;
    }

    /**
     * @return long Registration token of the copied-into image
     */
    public long getDestinationRegistrationToken() {
        return m_destination_registration_token;
    }

    /**
     * @return ResourceRequestBatch Physical requirements of this frame
     */
    public ResourceRequestBatch getRequestBatch() {
        return m_request_batch;
    }

    /**
     * @return FramePlan Compiled plan of this frame
     */
    public FramePlan getFramePlan() {
        return m_frame_plan;
    }

    /**
     * @return RenderTaskBatch Batch carrying the single composite task
     */
    public RenderTaskBatch getTaskBatch() {
        return m_task_batch;
    }

    /**
     * @return MaterialsEncodingFixtures Material the frame's task draws with, already bound to the
     *         frame's source image and colour format; null when the frame carries no material
     */
    public MaterialsEncodingFixtures getMaterialFixtures() {
        return m_material_fixtures;
    }

    private static RenderingOperationException failure(String operationName, String detail,
                                                        Throwable cause) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, operationName, detail, cause));
    }
}
