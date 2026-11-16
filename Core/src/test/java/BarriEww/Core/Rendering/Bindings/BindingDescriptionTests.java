package BarriEww.Core.Rendering.Bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import BarriEww.Core.CommandStream.CommandStreamCompareOperation;
import BarriEww.Core.CommandStream.CommandStreamCullMode;
import BarriEww.Core.CommandStream.CommandStreamFrontFace;
import BarriEww.Core.CommandStream.CommandStreamImageFormat;
import BarriEww.Core.CommandStream.CommandStreamPrimitiveTopology;
import BarriEww.Core.Rendering.Materials.MaterialClassification;
import BarriEww.Core.Rendering.Materials.MaterialRenderState;
import BarriEww.Core.Rendering.Materials.ShaderStageProgram;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for sampler, layout and pipeline descriptions. */
class BindingDescriptionTests {

    private static SamplerDescription createSampler(SamplerFilter filter) {
        return new SamplerDescription(filter, SamplerFilter.LINEAR, SamplerFilter.NEAREST,
                SamplerAddressMode.REPEAT, SamplerAddressMode.CLAMP_TO_EDGE,
                SamplerAddressMode.CLAMP_TO_BORDER, 0.0f, 8.0f, 0.5f, 4.0f, true, false,
                CommandStreamCompareOperation.LESS, SamplerBorderColor.OPAQUE_BLACK);
    }

    private static BindingSlotDescription createSlot(String channelName, int bindingIndex) {
        return new BindingSlotDescription(channelName, 0, bindingIndex, 1,
                DescriptorKind.SAMPLED_IMAGE, Set.of(ShaderStage.FRAGMENT),
                BindingFrequency.MATERIAL, false);
    }

    private static MaterialRenderState createRenderState() {
        return new MaterialRenderState(MaterialClassification.OPAQUE, true, true,
                CommandStreamCompareOperation.LESS, CommandStreamCullMode.BACK,
                CommandStreamFrontFace.COUNTER_CLOCKWISE);
    }

    @Test
    void samplerExposesEveryFieldAndValidatesRange() {
        SamplerDescription sampler = createSampler(SamplerFilter.LINEAR);

        assertEquals(SamplerFilter.LINEAR, sampler.getMinificationFilter());
        assertEquals(SamplerFilter.LINEAR, sampler.getMagnificationFilter());
        assertEquals(SamplerFilter.NEAREST, sampler.getMipmapFilter());
        assertEquals(SamplerAddressMode.REPEAT, sampler.getHorizontalAddress());
        assertEquals(SamplerAddressMode.CLAMP_TO_EDGE, sampler.getVerticalAddress());
        assertEquals(SamplerAddressMode.CLAMP_TO_BORDER, sampler.getDepthAddress());
        assertEquals(0.0f, sampler.getMinimumLevelOfDetail(), 0.0f);
        assertEquals(8.0f, sampler.getMaximumLevelOfDetail(), 0.0f);
        assertEquals(0.5f, sampler.getLevelOfDetailBias(), 0.0f);
        assertEquals(4.0f, sampler.getMaximumAnisotropy(), 0.0f);
        assertTrue(sampler.isAnisotropyEnabled());
        assertEquals(false, sampler.isComparisonEnabled());
        assertEquals(CommandStreamCompareOperation.LESS, sampler.getComparisonOperation());
        assertEquals(SamplerBorderColor.OPAQUE_BLACK, sampler.getBorderColor());

        assertThrows(IllegalArgumentException.class, () -> new SamplerDescription(
                SamplerFilter.LINEAR, SamplerFilter.LINEAR, SamplerFilter.LINEAR,
                SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT,
                4.0f, 1.0f, 0.0f, 1.0f, false, false, CommandStreamCompareOperation.LESS,
                SamplerBorderColor.OPAQUE_BLACK));
        assertThrows(IllegalArgumentException.class, () -> new SamplerDescription(
                SamplerFilter.LINEAR, SamplerFilter.LINEAR, SamplerFilter.LINEAR,
                SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT,
                0.0f, 1.0f, 0.0f, 0.5f, false, false, CommandStreamCompareOperation.LESS,
                SamplerBorderColor.OPAQUE_BLACK));
        assertThrows(IllegalArgumentException.class, () -> new SamplerDescription(
                SamplerFilter.LINEAR, SamplerFilter.LINEAR, SamplerFilter.LINEAR,
                SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT, SamplerAddressMode.REPEAT,
                0.0f, Float.NaN, 0.0f, 1.0f, false, false, CommandStreamCompareOperation.LESS,
                SamplerBorderColor.OPAQUE_BLACK));
    }

    @Test
    void slotAndLayoutRejectInvalidIndicesAndDuplicates() {
        BindingSlotDescription slot = createSlot("albedo", 2);
        assertEquals("albedo", slot.getChannelName());
        assertEquals(0, slot.getSetIndex());
        assertEquals(2, slot.getBindingIndex());
        assertEquals(1, slot.getElementCount());
        assertEquals(DescriptorKind.SAMPLED_IMAGE, slot.getDescriptorKind());
        assertEquals(Set.of(ShaderStage.FRAGMENT), slot.getVisibleStages());
        assertEquals(BindingFrequency.MATERIAL, slot.getFrequency());
        assertEquals(false, slot.isOptional());
        assertTrue(slot.toString().contains("albedo"));
        assertEquals(slot, createSlot("albedo", 2));
        assertEquals(slot.hashCode(), createSlot("albedo", 2).hashCode());

        assertThrows(IllegalArgumentException.class,
                () -> new BindingSlotDescription(" ", 0, 0, 1, DescriptorKind.SAMPLER,
                        Set.of(ShaderStage.VERTEX), BindingFrequency.PASS, false));
        assertThrows(IllegalArgumentException.class,
                () -> new BindingSlotDescription("albedo", -1, 0, 1, DescriptorKind.SAMPLER,
                        Set.of(ShaderStage.VERTEX), BindingFrequency.PASS, false));
        assertThrows(IllegalArgumentException.class,
                () -> new BindingSlotDescription("albedo", 0, 0, 0, DescriptorKind.SAMPLER,
                        Set.of(ShaderStage.VERTEX), BindingFrequency.PASS, false));
        assertThrows(IllegalArgumentException.class,
                () -> new BindingSlotDescription("albedo", 0, 0, 1, DescriptorKind.SAMPLER,
                        Set.of(), BindingFrequency.PASS, false));

        BindingLayoutDescription layout = new BindingLayoutDescription(1L,
                List.of(createSlot("albedo", 0), createSlot("normal", 1)), 16,
                Set.of(ShaderStage.VERTEX, ShaderStage.FRAGMENT));
        assertEquals(1L, layout.getInterfaceVersion());
        assertEquals(2, layout.getSlots().size());
        assertEquals(16, layout.getPushConstantByteSize());
        assertEquals(Set.of(ShaderStage.VERTEX, ShaderStage.FRAGMENT),
                layout.getPushConstantStages());

        assertThrows(IllegalArgumentException.class, () -> new BindingLayoutDescription(0L,
                List.of(), 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new BindingLayoutDescription(1L,
                List.of(createSlot("albedo", 0), createSlot("albedoAgain", 0)), 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new BindingLayoutDescription(1L,
                List.of(), 6, Set.of(ShaderStage.VERTEX)));
        assertThrows(IllegalArgumentException.class, () -> new BindingLayoutDescription(1L,
                List.of(), 8, Set.of()));
    }

    @Test
    void pipelineValidatesStageCombinations() {
        PipelineAttachmentDescription attachments = new PipelineAttachmentDescription(
                List.of(CommandStreamImageFormat.R8G8B8A8_UNORM), null, 1);
        ShaderStageProgram vertexProgram = new ShaderStageProgram(ShaderStage.VERTEX, "main",
                new byte[] {1, 2, 3});
        ShaderStageProgram fragmentProgram = new ShaderStageProgram(ShaderStage.FRAGMENT, "main",
                new byte[] {4, 5});
        ShaderStageProgram computeProgram = new ShaderStageProgram(ShaderStage.COMPUTE, "main",
                new byte[] {6});

        PipelineDescription graphicsPipeline = new PipelineDescription(
                List.of(vertexProgram, fragmentProgram), 1L,
                new BindingLayoutDescription(1L, List.of(createSlot("albedo", 0)), 0, Set.of()),
                1L, attachments, createRenderState(), PipelineBlendPreset.STRAIGHT_ALPHA,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST);
        assertEquals(2, graphicsPipeline.getStagePrograms().size());
        assertEquals(1L, graphicsPipeline.getShaderContentVersion());
        assertEquals(attachments, graphicsPipeline.getAttachments());
        assertEquals(PipelineBlendPreset.STRAIGHT_ALPHA, graphicsPipeline.getBlendPreset());
        assertEquals(CommandStreamPrimitiveTopology.TRIANGLE_LIST,
                graphicsPipeline.getPrimitiveTopology());

        PipelineDescription computePipeline = new PipelineDescription(List.of(computeProgram), 1L,
                new BindingLayoutDescription(1L, List.of(), 0, Set.of()), 1L, null,
                createRenderState(), PipelineBlendPreset.DISABLED,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST);
        assertEquals(null, computePipeline.getAttachments());

        assertThrows(IllegalArgumentException.class, () -> new PipelineDescription(
                List.of(vertexProgram, convertToCompute(computeProgram)), 1L,
                new BindingLayoutDescription(1L, List.of(), 0, Set.of()), 1L, attachments,
                createRenderState(), PipelineBlendPreset.DISABLED,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST));
        assertThrows(IllegalArgumentException.class, () -> new PipelineDescription(
                List.of(fragmentProgram, vertexProgram, convertToCompute(computeProgram)), 1L,
                new BindingLayoutDescription(1L, List.of(), 0, Set.of()), 1L, attachments,
                createRenderState(), PipelineBlendPreset.DISABLED,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST));
        assertThrows(IllegalArgumentException.class, () -> new PipelineDescription(
                List.of(vertexProgram), 1L,
                new BindingLayoutDescription(1L, List.of(), 0, Set.of()), 1L, null,
                createRenderState(), PipelineBlendPreset.DISABLED,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST));
        assertThrows(IllegalArgumentException.class, () -> new PipelineDescription(
                List.of(computeProgram), 1L,
                new BindingLayoutDescription(1L, List.of(), 0, Set.of()), 1L, attachments,
                createRenderState(), PipelineBlendPreset.DISABLED,
                CommandStreamPrimitiveTopology.TRIANGLE_LIST));
    }

    private static ShaderStageProgram convertToCompute(ShaderStageProgram program) {
        return program;
    }

    @Test
    void pipelineAttachmentAndProgramsValidateSizes() {
        assertThrows(IllegalArgumentException.class,
                () -> new PipelineAttachmentDescription(List.of(), null, 1));
        assertThrows(IllegalArgumentException.class, () -> new PipelineAttachmentDescription(
                List.of(CommandStreamImageFormat.R8G8B8A8_UNORM), null, 3));
        assertThrows(IllegalArgumentException.class, () -> new ShaderStageProgram(
                ShaderStage.VERTEX, " ", new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> new ShaderStageProgram(
                ShaderStage.VERTEX, "main", new byte[0]));
        ShaderStageProgram program = new ShaderStageProgram(ShaderStage.VERTEX, "main",
                new byte[] {1, 2});
        byte[] programBytes = program.getProgramBytes();
        programBytes[0] = 9;
        assertEquals(1, program.getProgramBytes()[0]);
        assertTrue(program.toString().contains("2 bytes"));
    }
}
