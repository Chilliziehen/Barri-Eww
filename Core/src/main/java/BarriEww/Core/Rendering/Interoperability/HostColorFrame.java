package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Execution.RenderTaskBatch;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.DeviceCapabilities;
import BarriEww.Core.Rendering.Foundation.ExecutionIdentity;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Foundation.ResourceHandle;
import BarriEww.Core.Rendering.Foundation.ResourceRange;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.FramePlan;
import BarriEww.Core.Rendering.Graph.GraphDefinition;
import BarriEww.Core.Rendering.Graph.GraphIdentityAllocator;
import BarriEww.Core.Rendering.Graph.GraphPreparationTransaction;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.PlannedPass;
import BarriEww.Core.Rendering.Graph.RenderArea;
import BarriEww.Core.Rendering.Graph.RenderGraphCompiler;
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
import BarriEww.Core.Rendering.Scene.RenderingGraphFactory;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: One instance describes one frame of one host image; build it on the thread that
 * owns the runtime and execute it once.
 * Minimal frame over a host-owned colour image: the image is requested as BORROWED under an external
 * registration token, one clear producer writes it and a single output exposes the same image. In
 * READBACK mode that output is a readback, so executing the frame returns the host texture's bytes
 * through the runtime's own copy step; in PRESENTATION mode it is a presentation output, so the host
 * presents the image instead of copying it back.
 */
public final class HostColorFrame {
    /** The two ways a host colour frame can hand its written image back to the host. */
    public enum OutputMode {
        /** The image is exposed as a READBACK output and the runtime copies it to host bytes. */
        READBACK,
        /** The image is exposed as a PRESENTATION output and the host presents it directly. */
        PRESENTATION
    }

    private final ResourceHandle m_color_handle;
    private final long m_registration_token;
    private final FramePlan m_frame_plan;
    private final ResourceRequestBatch m_request_batch;
    private final RenderTaskBatch m_task_batch;
    private final ReadbackDeclaration m_readback;
    private final OutputMode m_output_mode;

    private HostColorFrame(ResourceHandle colorHandle, long registrationToken, FramePlan framePlan,
                           ResourceRequestBatch requestBatch, RenderTaskBatch taskBatch,
                           ReadbackDeclaration readback, OutputMode outputMode) {
        m_color_handle = colorHandle;
        m_registration_token = registrationToken;
        m_frame_plan = framePlan;
        m_request_batch = requestBatch;
        m_task_batch = taskBatch;
        m_readback = readback;
        m_output_mode = outputMode;
    }

    /**
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of the definition
     * @param ExecutionIdentity executionIdentity Execution this frame belongs to
     * @param CommandStreamImageFormat colorFormat Host colour image format
     * @param int width Host colour image width in texels
     * @param int height Host colour image height in texels
     * @param double[] clearColor Four clear values the producer writes
     * @param String readbackOutputName Name of the single readback output
     * @param long registrationToken External registration token of the imported image
     * @param DeviceCapabilities capabilities Capabilities of the attached device
     * @param RenderingLimits limits Budgets of the execution
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return HostColorFrame Prepared frame, ready to execute
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static HostColorFrame prepare(long graphIdentifier, long definitionRevision,
                                         ExecutionIdentity executionIdentity,
                                         CommandStreamImageFormat colorFormat, int width,
                                         int height, double[] clearColor,
                                         String readbackOutputName, long registrationToken,
                                         DeviceCapabilities capabilities, RenderingLimits limits,
                                         long frameTableIdentifier)
            throws RenderingOperationException {
        return prepareFrame(graphIdentifier, definitionRevision, executionIdentity, colorFormat,
                width, height, clearColor, readbackOutputName, registrationToken, capabilities,
                limits, frameTableIdentifier, OutputMode.READBACK);
    }

    /**
     * @note ThreadSafety: One instance describes one frame of one host image.
     * Prepares the presentation twin of {@link #prepare}: same clear producer over the borrowed
     * host image, but the frame's only output is a PRESENTATION output, so the caller presents that
     * image instead of receiving a copy of its bytes.
     *
     * @param long graphIdentifier Stable graph identity
     * @param long definitionRevision Revision of the definition
     * @param ExecutionIdentity executionIdentity Execution this frame belongs to
     * @param CommandStreamImageFormat colorFormat Host colour image format
     * @param int width Host colour image width in texels
     * @param int height Host colour image height in texels
     * @param double[] clearColor Four clear values the producer writes
     * @param String presentationOutputName Name of the single presentation output
     * @param long registrationToken External registration token of the imported image
     * @param DeviceCapabilities capabilities Capabilities of the attached device
     * @param RenderingLimits limits Budgets of the execution
     * @param long frameTableIdentifier Frame table identity used by the resource view
     * @return HostColorFrame Prepared presentation frame, ready to execute
     * @throws RenderingOperationException When the definition, preparation or compile fails
     */
    public static HostColorFrame preparePresentation(long graphIdentifier, long definitionRevision,
                                                     ExecutionIdentity executionIdentity,
                                                     CommandStreamImageFormat colorFormat,
                                                     int width, int height, double[] clearColor,
                                                     String presentationOutputName,
                                                     long registrationToken,
                                                     DeviceCapabilities capabilities,
                                                     RenderingLimits limits,
                                                     long frameTableIdentifier)
            throws RenderingOperationException {
        return prepareFrame(graphIdentifier, definitionRevision, executionIdentity, colorFormat,
                width, height, clearColor, presentationOutputName, registrationToken, capabilities,
                limits, frameTableIdentifier, OutputMode.PRESENTATION);
    }

    private static HostColorFrame prepareFrame(long graphIdentifier, long definitionRevision,
                                               ExecutionIdentity executionIdentity,
                                               CommandStreamImageFormat colorFormat, int width,
                                               int height, double[] clearColor,
                                               String outputName, long registrationToken,
                                               DeviceCapabilities capabilities,
                                               RenderingLimits limits, long frameTableIdentifier,
                                               OutputMode outputMode)
            throws RenderingOperationException {
        Objects.requireNonNull(executionIdentity, "executionIdentity");
        Objects.requireNonNull(colorFormat, "colorFormat");
        Objects.requireNonNull(clearColor, "clearColor");
        Objects.requireNonNull(outputName, "outputName");
        Objects.requireNonNull(capabilities, "capabilities");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(outputMode, "outputMode");
        if (registrationToken <= 0L) {
            throw failure("prepare", "the external registration token must be positive", null);
        }
        /* A presentation frame needs no copy, so it declares only the attachment use. */
        final Set<ResourceUsage> usages = outputMode == OutputMode.PRESENTATION
                ? Set.of(ResourceUsage.COLOR_ATTACHMENT)
                : Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE);
        final ImageResourceDescription description = new ImageResourceDescription(
                ResourceOwnership.BORROWED, ImageDimension.TWO_DIMENSIONAL, colorFormat, width,
                height, 1, 1, 1, 1, usages);
        final ResourceRange colorRange = description.getWholeRange();
        final LogicalResourceRegistry registry = new LogicalResourceRegistry(graphIdentifier, 4);
        final ResourceHandle colorHandle;
        try (ResourceEditTransaction transaction = registry.beginEdit(definitionRevision)) {
            colorHandle = transaction.create(description, List.of(), List.of(colorRange));
            transaction.commit();
        }
        final LogicalResourceSnapshot snapshot = registry.freeze(executionIdentity);
        final GraphDefinition definition = outputMode == OutputMode.PRESENTATION
                ? RenderingGraphFactory.createPresentationGraph(graphIdentifier,
                        definitionRevision, colorHandle, colorRange, clearColor, width, height,
                        outputName, new GraphIdentityAllocator())
                : RenderingGraphFactory.createHostColorGraph(graphIdentifier, definitionRevision,
                        colorHandle, colorRange, clearColor, width, height, outputName,
                        new GraphIdentityAllocator());
        final GraphPreparationTransaction preparation = new GraphPreparationTransaction(
                executionIdentity, definition, List.of(), limits, definitionRevision,
                new GraphIdentityAllocator());
        final long clearPassIdentifier = definition.getPassNodes().get(0).getPassIdentifier();
        final MaterialSelectionSnapshot emptySelection =
                new MaterialSelectionSnapshot(executionIdentity, Map.of());
        preparation.openPassEditor(clearPassIdentifier)
                .finish(true, emptySelection, List.of(), 1L);
        final FramePlan framePlan = new RenderGraphCompiler().compile(
                preparation.freeze(snapshot), capabilities, limits);

        final ResourceRequestBatch requestBatch = new ResourceRequestBatch(executionIdentity,
                List.of(new ResourceRequestEntry(colorHandle, definitionRevision,
                        definitionRevision, description, List.of(colorRange), List.of(),
                        registrationToken)),
                List.of(), List.of());
        final RenderTaskBuilder taskBuilder = new RenderTaskBuilder(framePlan,
                new FrameResourceView(executionIdentity, frameTableIdentifier), limits);
        final PlannedPass clearPass = framePlan.getPasses().get(0);
        taskBuilder.beginSubmissionBatch(clearPass.getPassIdentifier(),
                clearPass.getStableOrderIndex(), List.of());
        final RenderTaskBatch taskBatch = taskBuilder.finish();
        final ReadbackDeclaration readback = outputMode == OutputMode.PRESENTATION
                ? null
                : new ReadbackDeclaration(outputName, 0L, Math.toIntExact((long) width * height
                    * (colorFormat == CommandStreamImageFormat.R16G16B16A16_FLOAT ? 8L : 4L)));
        return new HostColorFrame(colorHandle, registrationToken, framePlan, requestBatch,
                taskBatch, readback, outputMode);
    }

    /**
     * @param RenderingFrameExecutor executor Executor of the runtime that owns this frame
     * @return byte[] Readback bytes the runtime copied from the host image
     * @throws RenderingOperationException When realization, recording, submission or execution fails
     */
    public byte[] execute(RenderingFrameExecutor executor) throws RenderingOperationException {
        Objects.requireNonNull(executor, "executor");
        return executor.execute(m_frame_plan, m_request_batch, m_task_batch, m_readback)
            .getReadbackBytes();
    }

    /**
     * @note ThreadSafety: Pure function over immutable bytes.
     * Compares an 8-bit RGBA readback with the clear colour the frame wrote. Values are rounded to
     * 8 bits exactly like the hardware quantises them, so the comparison states the expected pixel
     * value instead of accepting a tolerance.
     *
     * @param byte[] readbackBytes Bytes the runtime copied, four per texel
     * @param double[] clearColor Four clear values in [0, 1]
     * @return int Number of texels whose RGBA equals the clear colour
     * @throws IllegalArgumentException When the byte count is not a whole number of texels
     */
    public static int countMatchingTexels(byte[] readbackBytes, double[] clearColor) {
        Objects.requireNonNull(readbackBytes, "readbackBytes");
        Objects.requireNonNull(clearColor, "clearColor");
        if (readbackBytes.length % 4 != 0) {
            throw new IllegalArgumentException(
                    "readback byte count is not a whole number of RGBA texels: "
                            + readbackBytes.length);
        }
        if (clearColor.length != 4) {
            throw new IllegalArgumentException("clear colour needs four values");
        }
        final int[] expectedChannels = new int[4];
        for (int channelIndex = 0; channelIndex < 4; channelIndex++) {
            final double clampedValue = Math.max(0.0, Math.min(1.0, clearColor[channelIndex]));
            expectedChannels[channelIndex] = (int) Math.round(clampedValue * 255.0);
        }
        int matchingTexelCount = 0;
        for (int texelOffset = 0; texelOffset < readbackBytes.length; texelOffset += 4) {
            boolean isMatching = true;
            for (int channelIndex = 0; channelIndex < 4; channelIndex++) {
                if ((readbackBytes[texelOffset + channelIndex] & 0xFF) != expectedChannels
                        [channelIndex]) {
                    isMatching = false;
                    break;
                }
            }
            if (isMatching) {
                matchingTexelCount++;
            }
        }
        return matchingTexelCount;
    }

    /**
     * @param byte[] readbackBytes Bytes the runtime copied, four per texel
     * @param double[] clearColor Four clear values in [0, 1]
     * @return boolean Whether every texel equals the clear colour
     */
    public static boolean matchesClearColor(byte[] readbackBytes, double[] clearColor) {
        return readbackBytes != null && readbackBytes.length > 0
            && countMatchingTexels(readbackBytes, clearColor) == readbackBytes.length / 4;
    }

    /**
     * @return ResourceHandle Logical handle of the borrowed host image
     */
    public ResourceHandle getColorHandle() {
        return m_color_handle;
    }

    /**
     * @return long External registration token the request carries
     */
    public long getRegistrationToken() {
        return m_registration_token;
    }

    /**
     * @return OutputMode Hand-back mode this frame was prepared with
     */
    public OutputMode getOutputMode() {
        return m_output_mode;
    }

    /**
     * @return FramePlan Compiled plan of this frame
     */
    public FramePlan getFramePlan() {
        return m_frame_plan;
    }

    /**
     * @return ResourceRequestBatch Physical requirements of this frame
     */
    public ResourceRequestBatch getRequestBatch() {
        return m_request_batch;
    }

    /**
     * @return RenderTaskBatch Scope-only task batch of this frame
     */
    public RenderTaskBatch getTaskBatch() {
        return m_task_batch;
    }

    /**
     * @return ReadbackDeclaration Readback this frame asks for
     */
    public ReadbackDeclaration getReadback() {
        return m_readback;
    }

    /**
     * @return boolean Whether the plan declares the host image as borrowed
     */
    public boolean isBorrowed() {
        return m_request_batch.getEntries().get(0).getDescription().getOwnership()
            == ResourceOwnership.BORROWED;
    }

    /**
     * @return boolean Whether the clear producer declares an attachment clear scope
     */
    public boolean hasClearScope() {
        return !m_frame_plan.getPasses().get(0).getPreparedPass().getRenderingScopes().isEmpty()
            && m_frame_plan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                .getAttachmentConfiguration().getColorAttachments().get(0).getLoadPolicy()
                == AttachmentLoadPolicy.CLEAR;
    }

    /**
     * @return boolean Whether the first use writes the image with an explicit clear
     */
    public boolean isClearedOnWrite() {
        return !m_frame_plan.getResourceUses().isEmpty()
            && m_frame_plan.getResourceUses().get(0).getAccessMode() == AccessMode.WRITE
            && m_frame_plan.getResourceUses().get(0).getInitializationAction()
                == InitializationAction.CLEAR
            && m_frame_plan.getResourceUses().get(0).getStorePolicy()
                == ResourceStorePolicy.STORE
            && m_frame_plan.getResourceUses().get(0).getWriteCoverage()
                == WriteCoverage.FULL_RANGE;
    }

    /**
     * @return boolean Whether the plan exposes the host image as a readback output
     */
    public boolean hasReadbackOutput() {
        return m_frame_plan.getOutputDeclarations().stream().anyMatch(declaration ->
            declaration.getOutputKind() == BarriEww.Core.Rendering.Graph.GraphOutputKind.READBACK);
    }

    /**
     * @return boolean Whether the definition keeps its single graphics pass
     */
    public boolean isGraphicsOnly() {
        return m_frame_plan.getPasses().size() == 1
            && m_frame_plan.getPasses().get(0).getExecutionDomain()
                == PassExecutionDomain.GRAPHICS
            && m_frame_plan.getPasses().get(0).getPreparedPass().getRenderingScopes().get(0)
                .getAttachmentConfiguration().getRenderArea().orElse(new RenderArea(0, 0, 1, 1))
                .getWidth()
                > 0;
    }

    /**
     * @return boolean Whether the frame's only batch carries no task
     */
    public boolean isScopeOnlyBatch() {
        return m_task_batch.getTasks().isEmpty() && m_task_batch.getSubmissionBatches().size() == 1
            && m_task_batch.getSubmissionBatches().get(0).isScopeOnly();
    }

    private static RenderingOperationException failure(String operationName, String detail,
                                                        Throwable cause) {
        return new RenderingOperationException(new RenderingFailure(
                RenderingErrorCode.INVALID_ARGUMENT, null, 0L, null, operationName, detail, cause));
    }
}
