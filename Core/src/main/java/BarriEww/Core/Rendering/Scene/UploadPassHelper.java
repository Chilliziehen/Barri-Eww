package BarriEww.Core.Rendering.Scene;

import BarriEww.Core.Rendering.Execution.PreparePassContext;
import BarriEww.Core.Rendering.Execution.RenderTaskBuilder;
import BarriEww.Core.Rendering.Execution.ResolvedPassContext;
import BarriEww.Core.Rendering.Extensions.PassExecutionHelper;
import BarriEww.Core.Rendering.Extensions.PreparedDrawerConfiguration;
import BarriEww.Core.Rendering.Foundation.AccessMode;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingLimits;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import BarriEww.Core.Rendering.Graph.GraphValidationException;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.RenderingDescriptionEditor;
import BarriEww.Core.Rendering.Graph.ResourceAccess;
import BarriEww.Core.Rendering.Graph.ResourceReference;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ResourceRequestBuilder;
import BarriEww.Core.Rendering.Resources.ResourceUpload;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: One instance belongs to one execution and one graph pass; created by the
 * graph factory on the coordination thread and never shared between executions.
 * Explicit upload producer. It is prepared after every consumer because a consumer only declares
 * the shader read; this helper collects the upload candidates of its own pass, proves that no two
 * producers write overlapping bytes with different content, declares the destination writes and
 * seals the pass so no later candidate can change it.
 */
public final class UploadPassHelper implements PassExecutionHelper {
    /** Stable helper type identifier. */
    public static final String m_helper_type_identifier = "builtin.upload.v1";
    /** Implementation revision of this helper. */
    public static final long m_implementation_revision = 1L;

    private static final int m_default_maximum_uploads_per_task = 64;

    private final long m_pass_identifier;
    private final RenderingLimits m_rendering_limits;
    private final int m_maximum_uploads_per_task;
    private BarriEww.Core.Rendering.Foundation.ExecutionIdentity m_request_identity;
    private UploadDrawerConfiguration m_published_configuration;
    private List<ResourceUpload> m_sealed_uploads = List.of();

    /**
     * @param long passIdentifier Upload producer pass this helper owns
     * @param RenderingLimits renderingLimits Budgets of the owning execution
     * @throws IllegalArgumentException When the identity is not positive
     */
    public UploadPassHelper(long passIdentifier, RenderingLimits renderingLimits) {
        this(passIdentifier, renderingLimits, m_default_maximum_uploads_per_task);
    }

    /**
     * @param long passIdentifier Upload producer pass this helper owns
     * @param RenderingLimits renderingLimits Budgets of the owning execution
     * @param int maximumUploadsPerTask Positive chunk size of one UPLOAD task
     * @throws IllegalArgumentException When an argument is outside its domain
     */
    public UploadPassHelper(long passIdentifier, RenderingLimits renderingLimits,
                            int maximumUploadsPerTask) {
        if (passIdentifier <= 0L) {
            throw new IllegalArgumentException(
                    "passIdentifier must be positive: " + passIdentifier);
        }
        if (maximumUploadsPerTask <= 0) {
            throw new IllegalArgumentException(
                    "maximumUploadsPerTask must be positive: " + maximumUploadsPerTask);
        }
        m_pass_identifier = passIdentifier;
        m_rendering_limits = Objects.requireNonNull(renderingLimits, "renderingLimits");
        m_maximum_uploads_per_task = maximumUploadsPerTask;
    }

    /**
     * @note ThreadSafety: Coordination thread, inside this pass's editor. Runs last among the
     * preparation steps so every consumer has declared its reads first.
     *
     * @param PreparePassContext context Context of this pass
     * @throws RenderingOperationException When a candidate contradicts the producer contract
     */
    @Override
    public void prepare(PreparePassContext context) throws RenderingOperationException {
        Objects.requireNonNull(context, "context");
        if (context.getPassIdentifier() != m_pass_identifier) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, null,
                    "prepared pass differs from the helper's pass");
        }
        m_sealed_uploads = List.copyOf(
                context.getRequestBuilder().getUploadsForPass(m_pass_identifier));
        m_published_configuration = declareUploadWrites(context.getEditor(),
                context.getRequestBuilder());
        if (m_published_configuration.getUploadCount() > 0) {
            context.addDrawerConfiguration(m_published_configuration);
        }
    }

    /**
     * @note ThreadSafety: Coordination thread, during task building.
     * Appends the UPLOAD tasks of the sealed candidates; a pass with no candidate publishes no
     * batch at all, so an empty producer never reaches the plan.
     *
     * @param ResolvedPassContext context Resolved plan and resources of this execution
     * @param RenderTaskBuilder taskBuilder Builder of this execution's batches
     * @throws RenderingOperationException When a candidate has no frozen write use
     */
    @Override
    public void buildTasks(ResolvedPassContext context, RenderTaskBuilder taskBuilder)
            throws RenderingOperationException {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(taskBuilder, "taskBuilder");
        if (m_sealed_uploads.isEmpty()) {
            return;
        }
        long batchIdentifier = taskBuilder.beginSubmissionBatch(m_pass_identifier,
                context.getPlannedPass().getStableOrderIndex(), List.of());
        UploadDrawer drawer = new UploadDrawer(m_maximum_uploads_per_task);
        drawer.appendUploadTasks(context.getFramePlan(), m_pass_identifier, m_sealed_uploads,
                taskBuilder, batchIdentifier, 0L, List.of());
    }

    /**
     * @note ThreadSafety: Coordination thread, inside one open pass editor. Runs last among the
     * preparation steps because every consumer must have declared its reads first.
     * Collects the pass's uploads, rejects conflicting overlapping producers, declares one
     * destination write per distinct target range, and seals the pass.
     *
     * @param RenderingDescriptionEditor editor Editor of the upload pass
     * @param ResourceRequestBuilder requestBuilder Builder holding the candidates
     * @return UploadDrawerConfiguration Drawer configuration of this producer
     * @throws RenderingOperationException When a candidate contradicts the pass contract
     * @throws GraphValidationException When the editor rejects a declared write
     */
    public UploadDrawerConfiguration declareUploadWrites(RenderingDescriptionEditor editor,
                                                         ResourceRequestBuilder requestBuilder)
            throws RenderingOperationException, GraphValidationException {
        Objects.requireNonNull(editor, "editor");
        Objects.requireNonNull(requestBuilder, "requestBuilder");
        if (requestBuilder.isUploadPassSealed(m_pass_identifier)) {
            throw failure(RenderingErrorCode.INVALID_ARGUMENT, null,
                    "upload pass is already sealed");
        }
        m_request_identity = requestBuilder.getExecutionIdentity();
        List<ResourceUpload> candidates = requestBuilder.getUploadsForPass(m_pass_identifier);
        List<ResourceUpload> distinctUploads = new ArrayList<>();
        long totalByteCount = 0L;
        for (ResourceUpload candidate : candidates) {
            if (candidate.getDeclaredPassIdentifier() != m_pass_identifier) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, candidate.getTargetHandle(),
                        "upload declares another producer pass");
            }
            ResourceUpload duplicate = findIdenticalUpload(distinctUploads, candidate);
            if (duplicate != null) {
                continue;
            }
            ResourceUpload conflict = findOverlappingUpload(distinctUploads, candidate);
            if (conflict != null) {
                throw failure(RenderingErrorCode.INVALID_ARGUMENT, candidate.getTargetHandle(),
                        "two producers write overlapping bytes with different content");
            }
            distinctUploads.add(candidate);
            try {
                totalByteCount = Math.addExact(totalByteCount,
                        candidate.getContentBytes().length);
            } catch (ArithmeticException overflow) {
                throw failure(RenderingErrorCode.BUDGET_EXCEEDED, candidate.getTargetHandle(),
                        "upload byte count overflows");
            }
        }
        if (totalByteCount > m_rendering_limits.getMaximumUploadByteCount()) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, null,
                    "upload byte budget is exhausted");
        }
        List<Long> uploadIdentifiers = new ArrayList<>(distinctUploads.size());
        List<ResourceAccess> destinationAccesses = new ArrayList<>(distinctUploads.size());
        for (ResourceUpload upload : distinctUploads) {
            uploadIdentifiers.add(upload.getUploadIdentifier());
            ResourceAccess access = new ResourceAccess(
                    ResourceReference.forLeaf(upload.getTargetHandle(), upload.getTargetRange()),
                    AccessMode.WRITE, usageOf(upload.getUploadKind()),
                    InitializationAction.NONE, WriteCoverage.FULL_RANGE,
                    ResourceStorePolicy.STORE, "upload producer");
            editor.addAccess(access);
            destinationAccesses.add(access);
        }
        requestBuilder.sealUploadPass(m_pass_identifier);
        return new UploadDrawerConfiguration(uploadIdentifiers, destinationAccesses,
                totalByteCount);
    }

    /**
     * @return long Upload producer pass this helper owns
     */
    public long getPassIdentifier() {
        return m_pass_identifier;
    }

    @Override
    public String getHelperTypeIdentifier() {
        return m_helper_type_identifier;
    }

    @Override
    public long getImplementationRevision() {
        return m_implementation_revision;
    }

    @Override
    public void validatePreparedConfiguration(PreparedDrawerConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        if (!UploadDrawerConfiguration.m_drawer_type_identifier
                .equals(configuration.getDrawerTypeIdentifier())) {
            throw new IllegalStateException(
                    "Drawer configuration belongs to another helper type: "
                            + configuration.getDrawerTypeIdentifier());
        }
        if (configuration.getImplementationRevision()
                != UploadDrawerConfiguration.m_implementation_revision) {
            throw new IllegalStateException(
                    "Drawer configuration revision does not match this helper");
        }
        configuration.validateImmutableSnapshot();
    }

    private static ResourceUsage usageOf(ResourceUploadKind uploadKind) {
        if (uploadKind == ResourceUploadKind.HOST_WRITE) {
            return ResourceUsage.HOST_WRITE;
        }
        return ResourceUsage.TRANSFER_DESTINATION;
    }

    private static ResourceUpload findIdenticalUpload(List<ResourceUpload> uploads,
                                                      ResourceUpload candidate) {
        for (ResourceUpload existing : uploads) {
            if (isIdentical(existing, candidate)) {
                return existing;
            }
        }
        return null;
    }

    private static ResourceUpload findOverlappingUpload(List<ResourceUpload> uploads,
                                                        ResourceUpload candidate) {
        for (ResourceUpload existing : uploads) {
            if (existing.getTargetHandle().equals(candidate.getTargetHandle())
                    && existing.getTargetRange().overlaps(candidate.getTargetRange())) {
                return existing;
            }
        }
        return null;
    }

    private static boolean isIdentical(ResourceUpload leftUpload, ResourceUpload rightUpload) {
        return leftUpload.getTargetHandle().equals(rightUpload.getTargetHandle())
                && leftUpload.getTargetRange().equals(rightUpload.getTargetRange())
                && leftUpload.getUploadKind() == rightUpload.getUploadKind()
                && leftUpload.getRowPitchBytes() == rightUpload.getRowPitchBytes()
                && leftUpload.getImagePitchBytes() == rightUpload.getImagePitchBytes()
                && Arrays.equals(leftUpload.getContentBytes(), rightUpload.getContentBytes());
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                BarriEww.Core.Rendering.Foundation.ResourceHandle
                                                        resourceHandle,
                                                String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode,
                m_request_identity, m_pass_identifier, resourceHandle, "uploadPass", detail,
                null));
    }
}
