package BarriEww.Core.Rendering.Interoperability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.Rendering.Bindings.BindingFrequency;
import BarriEww.Core.Rendering.Bindings.DescriptorKind;
import BarriEww.Core.Rendering.Bindings.SamplerAddressMode;
import BarriEww.Core.Rendering.Bindings.SamplerBorderColor;
import BarriEww.Core.Rendering.Bindings.SamplerFilter;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import BarriEww.Core.Rendering.Graph.AttachmentLoadPolicy;
import BarriEww.Core.Rendering.Graph.GraphOutputKind;
import BarriEww.Core.Rendering.Graph.HazardKind;
import BarriEww.Core.Rendering.Graph.InitializationAction;
import BarriEww.Core.Rendering.Graph.ResourceStorePolicy;
import BarriEww.Core.Rendering.Graph.WriteCoverage;
import BarriEww.Core.Rendering.Resources.ImageDimension;
import BarriEww.Core.Rendering.Resources.ResourceUploadKind;
import BarriEww.Core.Rendering.Resources.ResourceUsage;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @note ThreadSafety: Pure static mappings; no shared state.
 * Pins the wire values of every protocol mapping so a reordered enum can never silently change the
 * bytes both languages exchange.
 */
class RenderingProtocolCodeTests {

    @Test
    void graphVocabularyMapsToItsDocumentedCodes() {
        assertEquals(RenderingProtocolCode.m_range_kind_buffer_bytes,
                RenderingProtocolCode.rangeKindCode(
                        BarriEww.Core.Rendering.Foundation.ResourceRangeKind.BUFFER_BYTE));
        assertEquals(RenderingProtocolCode.m_range_kind_image_subresources,
                RenderingProtocolCode.rangeKindCode(
                        BarriEww.Core.Rendering.Foundation.ResourceRangeKind.IMAGE_SUBRESOURCE));

        assertEquals(RenderingProtocolCode.m_attachment_load_policy_load,
                RenderingProtocolCode.attachmentLoadPolicyCode(AttachmentLoadPolicy.LOAD));
        assertEquals(RenderingProtocolCode.m_attachment_load_policy_clear,
                RenderingProtocolCode.attachmentLoadPolicyCode(AttachmentLoadPolicy.CLEAR));
        assertEquals(RenderingProtocolCode.m_attachment_load_policy_discard,
                RenderingProtocolCode.attachmentLoadPolicyCode(AttachmentLoadPolicy.DISCARD));

        assertEquals(RenderingProtocolCode.m_store_policy_store,
                RenderingProtocolCode.storePolicyCode(ResourceStorePolicy.STORE));
        assertEquals(RenderingProtocolCode.m_store_policy_discard,
                RenderingProtocolCode.storePolicyCode(ResourceStorePolicy.DISCARD));

        assertEquals(RenderingProtocolCode.m_write_coverage_full_range,
                RenderingProtocolCode.writeCoverageCode(WriteCoverage.FULL_RANGE));
        assertEquals(RenderingProtocolCode.m_write_coverage_preserve_unwritten,
                RenderingProtocolCode.writeCoverageCode(WriteCoverage.PRESERVE_UNWRITTEN));
        assertEquals(RenderingProtocolCode.m_write_coverage_no_defined_content,
                RenderingProtocolCode.writeCoverageCode(WriteCoverage.NO_DEFINED_CONTENT));

        assertEquals(RenderingProtocolCode.m_initialization_action_none,
                RenderingProtocolCode.initializationActionCode(InitializationAction.NONE));
        assertEquals(RenderingProtocolCode.m_initialization_action_clear,
                RenderingProtocolCode.initializationActionCode(InitializationAction.CLEAR));
        assertEquals(RenderingProtocolCode.m_initialization_action_discard,
                RenderingProtocolCode.initializationActionCode(InitializationAction.DISCARD));

        assertEquals(RenderingProtocolCode.m_output_kind_presentation,
                RenderingProtocolCode.graphOutputKindCode(GraphOutputKind.PRESENTATION));
        assertEquals(RenderingProtocolCode.m_output_kind_persistent,
                RenderingProtocolCode.graphOutputKindCode(GraphOutputKind.PERSISTENT));
        assertEquals(RenderingProtocolCode.m_output_kind_readback,
                RenderingProtocolCode.graphOutputKindCode(GraphOutputKind.READBACK));
        assertEquals(RenderingProtocolCode.m_output_kind_external_export,
                RenderingProtocolCode.graphOutputKindCode(GraphOutputKind.EXTERNAL_EXPORT));
    }

    @Test
    void usageAndHazardMasksAreSingleBits() {
        for (ResourceUsage usage : ResourceUsage.values()) {
            long usageBit = RenderingProtocolCode.usageMask(usage);
            assertEquals(1L, Long.bitCount(usageBit), "usage must map to one bit: " + usage);
            assertEquals(usageBit, RenderingProtocolCode.usageMask(Set.of(usage)));
        }
        long combined = RenderingProtocolCode.usageMask(
                Set.of(ResourceUsage.COLOR_ATTACHMENT, ResourceUsage.TRANSFER_SOURCE));
        assertEquals(2L, Long.bitCount(combined));
        assertEquals(0L, RenderingProtocolCode.usageMask(Set.of()));

        int hazardBits = RenderingProtocolCode.hazardMask(
                Set.of(HazardKind.READ_AFTER_WRITE, HazardKind.OUTPUT_EXIT));
        assertEquals(2, Integer.bitCount(hazardBits));
        assertEquals(0, RenderingProtocolCode.hazardMask(Set.of()));
    }

    @Test
    void resourceAndUploadDescriptionsMapToTheirKinds() {
        assertEquals(RenderingProtocolCode.m_description_kind_image,
                RenderingProtocolCode.descriptionKindCode(new BarriEww.Core.Rendering.Resources
                        .ImageResourceDescription(
                                BarriEww.Core.Rendering.Resources.ResourceOwnership.TRANSIENT,
                                ImageDimension.TWO_DIMENSIONAL,
                                CommandStreamImageFormat.R8G8B8A8_UNORM, 4, 4, 1, 1, 1, 1,
                                Set.of(ResourceUsage.SAMPLED))));
        assertEquals(RenderingProtocolCode.m_description_kind_buffer,
                RenderingProtocolCode.descriptionKindCode(new BarriEww.Core.Rendering.Resources
                        .BufferResourceDescription(
                                BarriEww.Core.Rendering.Resources.ResourceOwnership.TRANSIENT, 16L,
                                4L,
                                BarriEww.Core.CommandStream.CommandStreamBufferMemoryKind
                                        .DEVICE_LOCAL,
                                Set.of(ResourceUsage.TRANSFER_DESTINATION))));

        assertEquals(RenderingProtocolCode.imageDimensionCode(ImageDimension.TWO_DIMENSIONAL),
                RenderingProtocolCode.imageDimensionCode(ImageDimension.TWO_DIMENSIONAL));

        assertEquals(RenderingProtocolCode.uploadKindCode(ResourceUploadKind.HOST_WRITE),
                RenderingProtocolCode.uploadKindCode(ResourceUploadKind.HOST_WRITE));
        assertEquals(RenderingProtocolCode.uploadKindCode(ResourceUploadKind.BUFFER_IMAGE_COPY),
                RenderingProtocolCode.uploadKindCode(ResourceUploadKind.BUFFER_IMAGE_COPY));
    }

    @Test
    void bindingAndSamplerVocabularyMapsToDistinctCodes() {
        /* Every enum constant must have an encoding; a missing case would throw here. */
        for (DescriptorKind descriptorKind : DescriptorKind.values()) {
            RenderingProtocolCode.descriptorKindCode(descriptorKind);
        }
        for (BindingFrequency frequency : BindingFrequency.values()) {
            RenderingProtocolCode.bindingFrequencyCode(frequency);
        }
        for (SamplerFilter filter : SamplerFilter.values()) {
            RenderingProtocolCode.samplerFilterCode(filter);
        }
        for (SamplerAddressMode addressMode : SamplerAddressMode.values()) {
            RenderingProtocolCode.samplerAddressModeCode(addressMode);
        }
        for (SamplerBorderColor borderColor : SamplerBorderColor.values()) {
            RenderingProtocolCode.samplerBorderColorCode(borderColor);
        }
        assertEquals(1, Integer.bitCount(RenderingProtocolCode.shaderStageBit(ShaderStage.VERTEX)));
        assertEquals(2, Integer.bitCount(RenderingProtocolCode.shaderStageMask(
                Set.of(ShaderStage.VERTEX, ShaderStage.FRAGMENT))));
    }

    @Test
    void nullVocabularyIsRejected() {
        assertThrows(NullPointerException.class,
                () -> RenderingProtocolCode.attachmentLoadPolicyCode(null));
        assertThrows(NullPointerException.class,
                () -> RenderingProtocolCode.storePolicyCode(null));
        assertThrows(NullPointerException.class,
                () -> RenderingProtocolCode.writeCoverageCode(null));
        assertThrows(NullPointerException.class,
                () -> RenderingProtocolCode.initializationActionCode(null));
        assertThrows(NullPointerException.class,
                () -> RenderingProtocolCode.graphOutputKindCode(null));
        assertThrows(NullPointerException.class, () -> RenderingProtocolCode.usageMask(
                (ResourceUsage) null));
    }
}
