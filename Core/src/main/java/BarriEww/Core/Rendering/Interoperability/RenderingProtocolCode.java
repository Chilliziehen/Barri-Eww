package BarriEww.Core.Rendering.Interoperability;

import BarriEww.Core.Rendering.Foundation.ResourceKind;
import BarriEww.Core.Rendering.Foundation.ResourceRangeKind;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.HazardKind;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.PassExecutionDomain;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ResourceDescription;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable constant table; safe to share across threads.
 * Explicit protocol values of the 0.2 rendering records. Every mapping is spelled out here because
 * declaration order of the Java enums is never a wire value, and unknown wire values must fail
 * instead of falling back to a default.
 */
public final class RenderingProtocolCode {
    /** Resource range kind of a byte interval over one buffer. */
    public static final int m_range_kind_buffer_bytes = 1;
    /** Resource range kind of a subresource box over one image. */
    public static final int m_range_kind_image_subresources = 2;

    /** Access mode that only reads. */
    public static final int m_access_mode_read = 1;
    /** Access mode that only writes. */
    public static final int m_access_mode_write = 2;
    /** Access mode that reads and writes. */
    public static final int m_access_mode_read_write = 3;

    /** Initialization action that keeps previous content. */
    public static final int m_initialization_action_none = 1;
    /** Initialization action that clears the range. */
    public static final int m_initialization_action_clear = 2;
    /** Initialization action that discards previous content. */
    public static final int m_initialization_action_discard = 3;

    /** Write coverage of the whole declared range. */
    public static final int m_write_coverage_full_range = 1;
    /** Write coverage that leaves unwritten content undefined. */
    public static final int m_write_coverage_preserve_unwritten = 2;
    /** Write coverage that defines no content at all. */
    public static final int m_write_coverage_no_defined_content = 3;

    /** Store policy that keeps results readable. */
    public static final int m_store_policy_store = 1;
    /** Store policy that discards results after the pass. */
    public static final int m_store_policy_discard = 2;

    /** Attachment load policy that keeps previous content. */
    public static final int m_attachment_load_policy_load = 1;
    /** Attachment load policy that clears the attachment. */
    public static final int m_attachment_load_policy_clear = 2;
    /** Attachment load policy that discards previous content. */
    public static final int m_attachment_load_policy_discard = 3;

    /** Pass execution domain of graphics work. */
    public static final int m_execution_domain_graphics = 1;
    /** Pass execution domain of compute work. */
    public static final int m_execution_domain_compute = 2;
    /** Pass execution domain of transfer work. */
    public static final int m_execution_domain_transfer = 3;

    /** Graph output handed to presentation. */
    public static final int m_output_kind_presentation = 1;
    /** Graph output that stays resident as a persistent resource. */
    public static final int m_output_kind_persistent = 2;
    /** Graph output read back to the host. */
    public static final int m_output_kind_readback = 3;
    /** Graph output exported to an external owner. */
    public static final int m_output_kind_external_export = 4;

    /** Usage bit of sampled reads. */
    public static final long m_usage_sampled = 1L;
    /** Usage bit of color attachment writes. */
    public static final long m_usage_color_attachment = 2L;
    /** Usage bit of depth/stencil attachment access. */
    public static final long m_usage_depth_stencil_attachment = 4L;
    /** Usage bit of storage reads and writes. */
    public static final long m_usage_storage = 8L;
    /** Usage bit of vertex input. */
    public static final long m_usage_vertex = 16L;
    /** Usage bit of index input. */
    public static final long m_usage_index = 32L;
    /** Usage bit of indirect argument input. */
    public static final long m_usage_indirect = 64L;
    /** Usage bit of transfer reads. */
    public static final long m_usage_transfer_source = 128L;
    /** Usage bit of transfer writes. */
    public static final long m_usage_transfer_destination = 256L;
    /** Usage bit of uniform reads. */
    public static final long m_usage_uniform = 512L;
    /** Usage bit of host writes. */
    public static final long m_usage_host_write = 1024L;
    /** Usage bit of presentation reads. */
    public static final long m_usage_present = 2048L;
    /** Usage bit of device address use. */
    public static final long m_usage_device_address = 4096L;
    /** Usage bit of host reads. */
    public static final long m_usage_host_read = 8192L;

    /** Hazard bit of a read after write. */
    public static final int m_hazard_read_after_write = 1;
    /** Hazard bit of a write after read. */
    public static final int m_hazard_write_after_read = 2;
    /** Hazard bit of a write after write. */
    public static final int m_hazard_write_after_write = 4;
    /** Hazard bit of a layout or state transition. */
    public static final int m_hazard_state_transition = 8;
    /** Hazard bit of an external entry dependency. */
    public static final int m_hazard_external_entry = 16;
    /** Hazard bit of an output exit dependency. */
    public static final int m_hazard_output_exit = 32;

    /** Flag bit of a planned pass with side effects outside the graph. */
    public static final int m_planned_pass_flag_side_effect = 1;
    /** Flag bit of a planned pass whose output must stay retained. */
    public static final int m_planned_pass_flag_retained_output = 2;

    /** Flag bit of a read-only depth/stencil attachment. */
    public static final int m_attachment_flag_read_only = 1;

    /** Flag bit of a lifetime whose backing belongs to the host. */
    public static final int m_lifetime_flag_externally_owned = 1;
    /** Flag bit of a lifetime exported as a graph output. */
    public static final int m_lifetime_flag_exported = 2;

    /** Description kind of an image request; it equals the IMAGE resource kind code. */
    public static final int m_description_kind_image = 1;
    /** Description kind of a buffer request; it equals the BUFFER resource kind code. */
    public static final int m_description_kind_buffer = 2;

    /** Upload kind of a direct host write into a mapped range. */
    public static final int m_upload_kind_host_write = 1;
    /** Upload kind of a staged buffer copy. */
    public static final int m_upload_kind_buffer_copy = 2;
    /** Upload kind of a staged buffer-to-image copy. */
    public static final int m_upload_kind_buffer_image_copy = 3;

    /** Image dimension of a one-dimensional image. */
    public static final int m_image_dimension_one_dimensional = 1;
    /** Image dimension of a two-dimensional image. */
    public static final int m_image_dimension_two_dimensional = 2;
    /** Image dimension of a three-dimensional image. */
    public static final int m_image_dimension_three_dimensional = 3;

    private RenderingProtocolCode() {
    }

    /**
     * @param PassExecutionDomain executionDomain Domain to encode
     * @return int Explicit protocol value of that domain
     */
    public static int executionDomainCode(PassExecutionDomain executionDomain) {
        return switch (Objects.requireNonNull(executionDomain, "executionDomain")) {
            case GRAPHICS -> m_execution_domain_graphics;
            case COMPUTE -> m_execution_domain_compute;
            case TRANSFER -> m_execution_domain_transfer;
        };
    }

    /**
     * @param ResourceRangeKind rangeKind Range kind to encode
     * @return int Explicit protocol value of that range kind
     */
    public static int rangeKindCode(ResourceRangeKind rangeKind) {
        return switch (Objects.requireNonNull(rangeKind, "rangeKind")) {
            case BUFFER_BYTE -> m_range_kind_buffer_bytes;
            case IMAGE_SUBRESOURCE -> m_range_kind_image_subresources;
        };
    }

    /**
     * @param ResourceKind resourceKind Logical resource kind to encode
     * @return int Explicit protocol value of that kind
     */
    public static int resourceKindCode(ResourceKind resourceKind) {
        return Objects.requireNonNull(resourceKind, "resourceKind").getProtocolCode();
    }

    /**
     * @param AttachmentLoadPolicy loadPolicy Load policy to encode
     * @return int Explicit protocol value of that load policy
     */
    public static int attachmentLoadPolicyCode(AttachmentLoadPolicy loadPolicy) {
        return switch (Objects.requireNonNull(loadPolicy, "loadPolicy")) {
            case LOAD -> m_attachment_load_policy_load;
            case CLEAR -> m_attachment_load_policy_clear;
            case DISCARD -> m_attachment_load_policy_discard;
        };
    }

    /**
     * @param ResourceStorePolicy storePolicy Store policy to encode
     * @return int Explicit protocol value of that store policy
     */
    public static int storePolicyCode(ResourceStorePolicy storePolicy) {
        return switch (Objects.requireNonNull(storePolicy, "storePolicy")) {
            case STORE -> m_store_policy_store;
            case DISCARD -> m_store_policy_discard;
        };
    }

    /**
     * @param WriteCoverage writeCoverage Coverage to encode
     * @return int Explicit protocol value of that coverage
     */
    public static int writeCoverageCode(WriteCoverage writeCoverage) {
        return switch (Objects.requireNonNull(writeCoverage, "writeCoverage")) {
            case FULL_RANGE -> m_write_coverage_full_range;
            case PRESERVE_UNWRITTEN -> m_write_coverage_preserve_unwritten;
            case NO_DEFINED_CONTENT -> m_write_coverage_no_defined_content;
        };
    }

    /**
     * @param InitializationAction initializationAction Action to encode
     * @return int Explicit protocol value of that action
     */
    public static int initializationActionCode(InitializationAction initializationAction) {
        return switch (Objects.requireNonNull(initializationAction, "initializationAction")) {
            case NONE -> m_initialization_action_none;
            case CLEAR -> m_initialization_action_clear;
            case DISCARD -> m_initialization_action_discard;
        };
    }

    /**
     * @param GraphOutputKind outputKind Output kind to encode
     * @return int Explicit protocol value of that kind
     */
    public static int graphOutputKindCode(GraphOutputKind outputKind) {
        return switch (Objects.requireNonNull(outputKind, "outputKind")) {
            case PRESENTATION -> m_output_kind_presentation;
            case PERSISTENT -> m_output_kind_persistent;
            case READBACK -> m_output_kind_readback;
            case EXTERNAL_EXPORT -> m_output_kind_external_export;
        };
    }

    /**
     * @param ResourceUsage usage Usage to encode
     * @return long Single usage bit of that usage
     */
    public static long usageMask(ResourceUsage usage) {
        return switch (Objects.requireNonNull(usage, "usage")) {
            case SAMPLED -> m_usage_sampled;
            case COLOR_ATTACHMENT -> m_usage_color_attachment;
            case DEPTH_STENCIL_ATTACHMENT -> m_usage_depth_stencil_attachment;
            case STORAGE -> m_usage_storage;
            case VERTEX -> m_usage_vertex;
            case INDEX -> m_usage_index;
            case INDIRECT -> m_usage_indirect;
            case TRANSFER_SOURCE -> m_usage_transfer_source;
            case TRANSFER_DESTINATION -> m_usage_transfer_destination;
            case UNIFORM -> m_usage_uniform;
            case HOST_WRITE -> m_usage_host_write;
            case PRESENT -> m_usage_present;
            case DEVICE_ADDRESS -> m_usage_device_address;
            case HOST_READ -> m_usage_host_read;
        };
    }

    /**
     * @param Set<ResourceUsage> usages Usages to encode
     * @return long Union of their usage bits
     */
    public static long usageMask(Set<ResourceUsage> usages) {
        long combinedMask = 0L;
        for (ResourceUsage usage : Objects.requireNonNull(usages, "usages")) {
            combinedMask |= usageMask(usage);
        }
        return combinedMask;
    }


    /**
     * @param ResourceDescription description Published resource description to classify
     * @return int Explicit description kind of that description
     * @throws IllegalArgumentException When a composite description has no wire encoding
     */
    public static int descriptionKindCode(ResourceDescription description) {
        Objects.requireNonNull(description, "description");
        return switch (description.getResourceKind()) {
            case IMAGE -> m_description_kind_image;
            case BUFFER -> m_description_kind_buffer;
            default -> throw new IllegalArgumentException(
                    "No description encoding for resource kind "
                            + description.getResourceKind());
        };
    }

    /**
     * @param ImageDimension imageDimension Dimension to encode
     * @return int Explicit protocol value of that dimension
     */
    public static int imageDimensionCode(ImageDimension imageDimension) {
        return switch (Objects.requireNonNull(imageDimension, "imageDimension")) {
            case ONE_DIMENSIONAL -> m_image_dimension_one_dimensional;
            case TWO_DIMENSIONAL -> m_image_dimension_two_dimensional;
            case THREE_DIMENSIONAL -> m_image_dimension_three_dimensional;
        };
    }

    /**
     * @param ResourceUploadKind uploadKind Upload kind to encode
     * @return int Explicit protocol value of that upload kind
     */
    public static int uploadKindCode(ResourceUploadKind uploadKind) {
        return switch (Objects.requireNonNull(uploadKind, "uploadKind")) {
            case HOST_WRITE -> m_upload_kind_host_write;
            case BUFFER_COPY -> m_upload_kind_buffer_copy;
            case BUFFER_IMAGE_COPY -> m_upload_kind_buffer_image_copy;
        };
    }

    /**
     * @param Set<HazardKind> hazardKinds Hazards to encode
     * @return int Union of their hazard bits
     */
    public static int hazardMask(Set<HazardKind> hazardKinds) {
        int combinedMask = 0;
        for (HazardKind hazardKind : Objects.requireNonNull(hazardKinds, "hazardKinds")) {
            combinedMask |= hazardBit(hazardKind);
        }
        return combinedMask;
    }

    private static int hazardBit(HazardKind hazardKind) {
        return switch (hazardKind) {
            case READ_AFTER_WRITE -> m_hazard_read_after_write;
            case WRITE_AFTER_READ -> m_hazard_write_after_read;
            case WRITE_AFTER_WRITE -> m_hazard_write_after_write;
            case STATE_TRANSITION -> m_hazard_state_transition;
            case EXTERNAL_ENTRY -> m_hazard_external_entry;
            case OUTPUT_EXIT -> m_hazard_output_exit;
        };
    }
}
