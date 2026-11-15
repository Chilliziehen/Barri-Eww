package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * @note ThreadSafety: Not thread-safe. One writer assembles one table on the single
 *       bake thread; never share an instance across threads.
 * Writes one GraphicsPipelineTable section (schema v0.1, §9.14, mirrored by the native
 * CommandStreamGraphicsPipelineTableValidator): an 8-byte header (pipelineCount, zero
 * reserved flags) then one fixed 80-byte record per pipeline — color attachment formats
 * are inlined (up to 8; unused indices zero), so the emitted size is exactly
 * 8 + pipelineCount * 80. Authoring errors (bad push range, missing attachments,
 * inconsistent depth state) fail fast here, mirroring the native validator (errors
 * shifted left). Shader-module slot existence is the native materialization's
 * cross-table check and deliberately not verified here.
 *
 * @warning MemoryOwnership: writeTo() borrows the caller's target segment (Arena-owned,
 *          §6.3); the writer never allocates or frees native memory.
 */
public final class CommandStreamGraphicsPipelineTableWriter {

    private static final ValueLayout.OfInt m_unaligned_little_endian_integer_layout =
            ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static final int m_maximum_color_attachment_count = 8;
    private static final int m_pipeline_record_byte_size = 80;
    private static final int m_maximum_push_constant_byte_size = 128;

    /**
     * @note ThreadSafety: Immutable value class; thread-safe.
     * The depth-testing state of one pipeline: the depth attachment format plus the
     * test/write enables and the compare operation used while testing.
     */
    public static final class DepthState {
        private final CommandStreamImageFormat m_depth_attachment_format;
        private final boolean m_depth_test_enabled;
        private final boolean m_depth_write_enabled;
        private final Optional<CommandStreamCompareOperation> m_depth_compare_operation;

        public DepthState(CommandStreamImageFormat depthAttachmentFormat, boolean depthTestEnabled, boolean depthWriteEnabled, Optional<CommandStreamCompareOperation> depthCompareOperation) {
            m_depth_attachment_format = depthAttachmentFormat;
            m_depth_test_enabled = depthTestEnabled;
            m_depth_write_enabled = depthWriteEnabled;
            m_depth_compare_operation = depthCompareOperation;
        }

        public CommandStreamImageFormat depthAttachmentFormat() {
            return m_depth_attachment_format;
        }

        public boolean isDepthTestEnabled() {
            return m_depth_test_enabled;
        }

        public boolean isDepthWriteEnabled() {
            return m_depth_write_enabled;
        }

        public Optional<CommandStreamCompareOperation> depthCompareOperation() {
            return m_depth_compare_operation;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof DepthState otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_depth_attachment_format, otherValue.m_depth_attachment_format) && java.util.Objects.equals(m_depth_test_enabled, otherValue.m_depth_test_enabled) && java.util.Objects.equals(m_depth_write_enabled, otherValue.m_depth_write_enabled) && java.util.Objects.equals(m_depth_compare_operation, otherValue.m_depth_compare_operation);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_depth_attachment_format, m_depth_test_enabled, m_depth_write_enabled, m_depth_compare_operation);
        }

        @Override
        public String toString() {
            return "DepthState[" + "depthAttachmentFormat=" + m_depth_attachment_format + ", " + "depthTestEnabled=" + m_depth_test_enabled + ", " + "depthWriteEnabled=" + m_depth_write_enabled + ", " + "depthCompareOperation=" + m_depth_compare_operation + "]";
        }
    }

    /** One collected pipeline: every compile-time-fixed field of its 80-byte record. */
    private static final class PendingPipeline {
        private final int m_vertex_shader_module_slot;
        private final int m_fragment_shader_module_slot;
        private final int m_push_constant_byte_size;
        private final CommandStreamPrimitiveTopology m_topology;
        private final List<CommandStreamImageFormat> m_color_attachment_formats;
        private final Optional<DepthState> m_depth_state;
        private final CommandStreamCullMode m_cull_mode;
        private final CommandStreamFrontFace m_front_face;

        public PendingPipeline(int vertexShaderModuleSlot, int fragmentShaderModuleSlot, int pushConstantByteSize, CommandStreamPrimitiveTopology topology, List<CommandStreamImageFormat> colorAttachmentFormats, Optional<DepthState> depthState, CommandStreamCullMode cullMode, CommandStreamFrontFace frontFace) {
            m_vertex_shader_module_slot = vertexShaderModuleSlot;
            m_fragment_shader_module_slot = fragmentShaderModuleSlot;
            m_push_constant_byte_size = pushConstantByteSize;
            m_topology = topology;
            m_color_attachment_formats = colorAttachmentFormats;
            m_depth_state = depthState;
            m_cull_mode = cullMode;
            m_front_face = frontFace;
        }

        public int vertexShaderModuleSlot() {
            return m_vertex_shader_module_slot;
        }

        public int fragmentShaderModuleSlot() {
            return m_fragment_shader_module_slot;
        }

        public int pushConstantByteSize() {
            return m_push_constant_byte_size;
        }

        public CommandStreamPrimitiveTopology topology() {
            return m_topology;
        }

        public List<CommandStreamImageFormat> colorAttachmentFormats() {
            return m_color_attachment_formats;
        }

        public Optional<DepthState> depthState() {
            return m_depth_state;
        }

        public CommandStreamCullMode cullMode() {
            return m_cull_mode;
        }

        public CommandStreamFrontFace frontFace() {
            return m_front_face;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PendingPipeline otherValue)) {
                return false;
            }
            return java.util.Objects.equals(m_vertex_shader_module_slot, otherValue.m_vertex_shader_module_slot) && java.util.Objects.equals(m_fragment_shader_module_slot, otherValue.m_fragment_shader_module_slot) && java.util.Objects.equals(m_push_constant_byte_size, otherValue.m_push_constant_byte_size) && java.util.Objects.equals(m_topology, otherValue.m_topology) && java.util.Objects.equals(m_color_attachment_formats, otherValue.m_color_attachment_formats) && java.util.Objects.equals(m_depth_state, otherValue.m_depth_state) && java.util.Objects.equals(m_cull_mode, otherValue.m_cull_mode) && java.util.Objects.equals(m_front_face, otherValue.m_front_face);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(m_vertex_shader_module_slot, m_fragment_shader_module_slot, m_push_constant_byte_size, m_topology, m_color_attachment_formats, m_depth_state, m_cull_mode, m_front_face);
        }

        @Override
        public String toString() {
            return "PendingPipeline[" + "vertexShaderModuleSlot=" + m_vertex_shader_module_slot + ", " + "fragmentShaderModuleSlot=" + m_fragment_shader_module_slot + ", " + "pushConstantByteSize=" + m_push_constant_byte_size + ", " + "topology=" + m_topology + ", " + "colorAttachmentFormats=" + m_color_attachment_formats + ", " + "depthState=" + m_depth_state + ", " + "cullMode=" + m_cull_mode + ", " + "frontFace=" + m_front_face + "]";
        }
    }

    private final List<PendingPipeline> m_pending_pipelines = new ArrayList<>();

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Registers one graphics pipeline and returns its slot number.
     *
     * @param int vertexShaderModuleSlot The vertex stage's ShaderModuleTable slot
     * @param int fragmentShaderModuleSlot The fragment stage's ShaderModuleTable slot
     * @param int pushConstantByteSize The push range visible to both stages; a multiple
     *        of 4 in [0, 128] (0 = no range)
     * @param CommandStreamPrimitiveTopology topology The input assembly topology
     * @param List<CommandStreamImageFormat> colorAttachmentFormats The color attachment
     *        formats in slot order; at most 8, each a color format
     * @param Optional<DepthState> depthState The depth attachment and testing state, or
     *        empty when the pipeline has no depth attachment
     * @param CommandStreamCullMode cullMode The rasterization cull mode
     * @param CommandStreamFrontFace frontFace The front-face winding order
     * @return int The pipeline slot BindGraphicsPipeline commands reference
     * @throws IllegalArgumentException When the pipeline violates the schema rules
     */
    public int addPipeline(int vertexShaderModuleSlot, int fragmentShaderModuleSlot,
                           int pushConstantByteSize,
                           CommandStreamPrimitiveTopology topology,
                           List<CommandStreamImageFormat> colorAttachmentFormats,
                           Optional<DepthState> depthState,
                           CommandStreamCullMode cullMode,
                           CommandStreamFrontFace frontFace) {
        if (pushConstantByteSize % 4 != 0 || pushConstantByteSize < 0
                || pushConstantByteSize > m_maximum_push_constant_byte_size) {
            throw new IllegalArgumentException(
                    "CommandStreamGraphicsPipelineTableWriter: pushConstantByteSize must be"
                            + " a multiple of 4 in [0, 128] but is " + pushConstantByteSize);
        }
        if (colorAttachmentFormats.size() > m_maximum_color_attachment_count) {
            throw new IllegalArgumentException(
                    "CommandStreamGraphicsPipelineTableWriter: at most 8 color attachments"
                            + " but " + colorAttachmentFormats.size() + " were given");
        }
        if (colorAttachmentFormats.isEmpty() && depthState.isEmpty()) {
            throw new IllegalArgumentException(
                    "CommandStreamGraphicsPipelineTableWriter: a pipeline needs at least"
                            + " one color or depth attachment");
        }
        for (CommandStreamImageFormat colorAttachmentFormat : colorAttachmentFormats) {
            if (isDepthCapableFormat(colorAttachmentFormat)) {
                throw new IllegalArgumentException(
                        "CommandStreamGraphicsPipelineTableWriter: " + colorAttachmentFormat
                                + " is not a color format");
            }
        }
        if (depthState.isPresent()) {
            DepthState presentDepthState = depthState.get();
            if (!isDepthCapableFormat(presentDepthState.depthAttachmentFormat())) {
                throw new IllegalArgumentException(
                        "CommandStreamGraphicsPipelineTableWriter: "
                                + presentDepthState.depthAttachmentFormat()
                                + " is not a depth-capable format");
            }
            if (presentDepthState.isDepthWriteEnabled()
                    && !presentDepthState.isDepthTestEnabled()) {
                throw new IllegalArgumentException(
                        "CommandStreamGraphicsPipelineTableWriter: depth writes require"
                                + " depth testing");
            }
            if (presentDepthState.isDepthTestEnabled()
                    != presentDepthState.depthCompareOperation().isPresent()) {
                throw new IllegalArgumentException(
                        "CommandStreamGraphicsPipelineTableWriter: the compare operation"
                                + " must be present exactly when depth testing is enabled");
            }
        }
        m_pending_pipelines.add(new PendingPipeline(vertexShaderModuleSlot,
                fragmentShaderModuleSlot, pushConstantByteSize, topology,
                List.copyOf(colorAttachmentFormats), depthState, cullMode, frontFace));
        return m_pending_pipelines.size() - 1;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * The exact byte size the next writeTo() will emit.
     *
     * @return long Header plus one 80-byte record per pipeline; always a multiple of 8
     */
    public long requiredByteSize() {
        return 8L + (long) m_pipeline_record_byte_size * m_pending_pipelines.size();
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Emits the complete table into targetSegment. The writer keeps no emission state,
     * so writeTo may be called again.
     *
     * @param MemorySegment targetSegment Destination; must be at least
     *        requiredByteSize() bytes
     * @return long The emitted byte size (equal to requiredByteSize())
     * @throws IllegalArgumentException When targetSegment is smaller than
     *         requiredByteSize()
     * @warning MemoryOwnership: targetSegment is borrowed; see the class note.
     */
    public long writeTo(MemorySegment targetSegment) {
        long totalByteSize = requiredByteSize();
        if (targetSegment.byteSize() < totalByteSize) {
            throw new IllegalArgumentException(
                    "CommandStreamGraphicsPipelineTableWriter: target segment holds "
                            + targetSegment.byteSize() + " bytes but the table needs "
                            + totalByteSize);
        }

        targetSegment.set(m_unaligned_little_endian_integer_layout, 0, m_pending_pipelines.size());
        targetSegment.set(m_unaligned_little_endian_integer_layout, 4, 0);

        long recordOffset = 8;
        for (PendingPipeline pendingPipeline : m_pending_pipelines) {
            Optional<DepthState> depthState = pendingPipeline.depthState();
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset,
                    pendingPipeline.vertexShaderModuleSlot());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 4,
                    pendingPipeline.fragmentShaderModuleSlot());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 8,
                    pendingPipeline.pushConstantByteSize());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 12,
                    pendingPipeline.topology().rawTopologyValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 16,
                    pendingPipeline.colorAttachmentFormats().size());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 20,
                    depthState.map(state -> state.depthAttachmentFormat()
                            .rawImageFormatValue()).orElse(0));
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 24,
                    depthState.map(state -> state.isDepthTestEnabled() ? 1 : 0).orElse(0));
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 28,
                    depthState.map(state -> state.isDepthWriteEnabled() ? 1 : 0).orElse(0));
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 32,
                    depthState.flatMap(DepthState::depthCompareOperation)
                            .map(CommandStreamCompareOperation::rawCompareOperationValue)
                            .orElse(0));
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 36,
                    pendingPipeline.cullMode().rawCullModeValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 40,
                    pendingPipeline.frontFace().rawFrontFaceValue());
            targetSegment.set(m_unaligned_little_endian_integer_layout, recordOffset + 44, 0);
            for (int formatIndex = 0; formatIndex < m_maximum_color_attachment_count;
                    ++formatIndex) {
                int formatValue =
                        formatIndex < pendingPipeline.colorAttachmentFormats().size()
                                ? pendingPipeline.colorAttachmentFormats().get(formatIndex)
                                        .rawImageFormatValue()
                                : 0;
                targetSegment.set(m_unaligned_little_endian_integer_layout,
                        recordOffset + 48 + 4L * formatIndex, formatValue);
            }
            recordOffset += m_pipeline_record_byte_size;
        }
        return totalByteSize;
    }

    /**
     * @note ThreadSafety: Thread-safe (pure function).
     * Whether the format carries a depth aspect (mirrors the native format catalog).
     *
     * @param CommandStreamImageFormat imageFormat The format to classify
     * @return boolean True for D32_FLOAT and D24_UNORM_S8_UINT
     */
    private static boolean isDepthCapableFormat(CommandStreamImageFormat imageFormat) {
        return imageFormat == CommandStreamImageFormat.D32_FLOAT
                || imageFormat == CommandStreamImageFormat.D24_UNORM_S8_UINT;
    }
}
