package BarriEww.Core.CommandStream;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;

/**
 * @note ThreadSafety: Not thread-safe. One writer owns one lane's segment during
 *       recording (the THREADED_RECORDING model gives every lane its own thread and its
 *       own segment, ADR-0001); never share an instance across threads.
 * Writes one BECS lane stream (ADR-0002 D3) into a preallocated MemorySegment using
 * explicit little-endian layouts (ADR-0002 D1). This is the slow-path reference writer
 * used by the bake pipeline and by tests; the JIT-generated recordLaneN() bodies will
 * later emit equivalent constant-offset writes directly.
 * Boundary: appends fail with IndexOutOfBoundsException when the segment is too small,
 * and IllegalStateException after finish(); finish() may only be called once.
 *
 * @warning MemoryOwnership: The writer BORROWS targetSegment; the caller's Arena owns
 *          it and must keep it alive until the written bytes were handed to the native
 *          side (§6.3). The writer never allocates or frees native memory.
 */
public final class CommandStreamWriter {

    private static final ValueLayout.OfShort m_little_endian_short_layout =
            ValueLayout.JAVA_SHORT.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt m_little_endian_integer_layout =
            ValueLayout.JAVA_INT.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong m_little_endian_long_layout =
            ValueLayout.JAVA_LONG.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfFloat m_little_endian_float_layout =
            ValueLayout.JAVA_FLOAT.withOrder(ByteOrder.LITTLE_ENDIAN);

    private final MemorySegment m_target_segment;
    private final int m_lane_index;
    private final long m_graph_hash;
    private long m_current_byte_offset;
    private int m_command_count;
    private boolean m_is_finished;

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Creates a writer positioned after the 32-byte header, which is written by
     * finish() once the command count and total size are known.
     *
     * @param MemorySegment targetSegment Preallocated destination; must be 8-byte
     *        aligned at its base and large enough for the stream being recorded
     * @param int laneIndex The lane this stream is compiled for
     * @param long graphHash The §8 artifact hash binding the stream to its graph
     * @warning MemoryOwnership: targetSegment is borrowed; see the class note.
     */
    public CommandStreamWriter(MemorySegment targetSegment, int laneIndex, long graphHash) {
        this.m_target_segment = targetSegment;
        this.m_lane_index = laneIndex;
        this.m_graph_hash = graphHash;
        this.m_current_byte_offset = CommandStreamFormat.m_stream_header_byte_size;
        this.m_command_count = 0;
        this.m_is_finished = false;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a Draw command (opcode 0x0010, ADR-0002 appendix A).
     *
     * @param int vertexCount Number of vertices to draw
     * @param int instanceCount Number of instances to draw
     * @param int firstVertex Offset of the first vertex
     * @param int firstInstance Offset of the first instance
     */
    public void appendDraw(int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        writeCommandHeader(CommandStreamOpcode.DRAW, 24);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, vertexCount);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, instanceCount);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 16, firstVertex);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 20, firstInstance);
        m_current_byte_offset += 24;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a BeginRendering command (opcode 0x0030, §9.11). Pinned payload layout
     * (mirrored by the native CommandBufferRecorder): +0 renderingTemplateSlot u32,
     * +4 reserved.
     *
     * @param int renderingTemplateSlot The RenderingTemplateTable slot to open
     */
    public void appendBeginRendering(int renderingTemplateSlot) {
        writeCommandHeader(CommandStreamOpcode.BEGIN_RENDERING, 16);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8,
                renderingTemplateSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, 0);
        m_current_byte_offset += 16;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends an EndRendering command (opcode 0x0031, §9.11; header-only, no payload).
     */
    public void appendEndRendering() {
        writeCommandHeader(CommandStreamOpcode.END_RENDERING, 8);
        m_current_byte_offset += 8;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a BindGraphicsPipeline command (opcode 0x0001, §9.11). Pinned payload
     * layout (mirrored by the native CommandBufferRecorder): +0 graphicsPipelineSlot
     * u32, +4 reserved.
     *
     * @param int graphicsPipelineSlot The GraphicsPipelineTable slot to bind
     */
    public void appendBindGraphicsPipeline(int graphicsPipelineSlot) {
        writeCommandHeader(CommandStreamOpcode.BIND_GRAPHICS_PIPELINE, 16);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8,
                graphicsPipelineSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, 0);
        m_current_byte_offset += 16;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a BindResourceBindings command (opcode 0x0009, 09 §6.1). Pinned payload layout
     * (mirrored by the native RenderingCommandDispatcher): +0 bindingSlot u32, +4 bindPoint u32
     * (graphics 1 / compute 2), +8 firstSet u32, +12 dynamicOffsetCount u32, +16 dynamic
     * offsets u32[]. The runtime accepts exactly 24 + 4N bytes, with no alignment padding.
     *
     * @param int bindingSlot Index into the batch's binding slots
     * @param int bindPoint Graphics (1) or compute (2) bind point
     * @param int firstSet First set number the binding covers
     * @param int[] dynamicOffsets Dynamic offsets in binding order
     */
    public void appendBindResourceBindings(int bindingSlot, int bindPoint, int firstSet,
                                           int[] dynamicOffsets) {
        final int commandByteSize = 24 + 4 * dynamicOffsets.length;
        writeCommandHeader(CommandStreamOpcode.BIND_RESOURCE_BINDINGS, commandByteSize);
        final long payloadOffset = m_current_byte_offset + 8L;
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset, bindingSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 4L, bindPoint);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 8L, firstSet);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 12L,
                dynamicOffsets.length);
        for (int offsetIndex = 0; offsetIndex < dynamicOffsets.length; offsetIndex++) {
            m_target_segment.set(m_little_endian_integer_layout,
                    payloadOffset + 16L + 4L * offsetIndex, dynamicOffsets[offsetIndex]);
        }
        m_current_byte_offset += commandByteSize;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a SetViewport command (opcode 0x0006, §9.11). Pinned payload layout
     * (mirrored by the native CommandBufferRecorder): six f32 values.
     *
     * @param float x The viewport x origin
     * @param float y The viewport y origin
     * @param float width The viewport width
     * @param float height The viewport height
     * @param float minDepth The minimum viewport depth
     * @param float maxDepth The maximum viewport depth
     */
    public void appendSetViewport(float x, float y, float width, float height,
                                  float minDepth, float maxDepth) {
        writeCommandHeader(CommandStreamOpcode.SET_VIEWPORT, 32);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 8, x);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 12, y);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 16, width);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 20, height);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 24, minDepth);
        m_target_segment.set(m_little_endian_float_layout, m_current_byte_offset + 28, maxDepth);
        m_current_byte_offset += 32;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a SetScissor command (opcode 0x0007, §9.11). Pinned payload layout
     * (mirrored by the native CommandBufferRecorder): +0 offsetX i32, +4 offsetY i32,
     * +8 width u32, +12 height u32.
     *
     * @param int offsetX The scissor x offset
     * @param int offsetY The scissor y offset
     * @param int width The scissor width
     * @param int height The scissor height
     */
    public void appendSetScissor(int offsetX, int offsetY, int width, int height) {
        writeCommandHeader(CommandStreamOpcode.SET_SCISSOR, 24);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, offsetX);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, offsetY);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 16, width);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 20, height);
        m_current_byte_offset += 24;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a DrawIndirect command (opcode 0x0012, §9.11) — the GPU-driven draw
     * whose arguments live in the referenced buffer at record-unknown values. Pinned
     * payload layout (mirrored by the native CommandBufferRecorder): +0 bufferSlot u32,
     * +4 drawCount u32, +8 bufferOffset u64, +16 strideByteCount u32, +20 reserved.
     * v0.1 recorders accept only drawCount 1 with strideByteCount 16.
     *
     * @param int bufferSlot Buffer table slot holding the draw arguments
     * @param int drawCount Number of consecutive argument structures (v0.1: 1)
     * @param long bufferOffset Byte offset of the first argument structure
     * @param int strideByteCount Byte stride between argument structures (v0.1: 16)
     */
    public void appendDrawIndirect(int bufferSlot, int drawCount, long bufferOffset,
                                   int strideByteCount) {
        writeCommandHeader(CommandStreamOpcode.DRAW_INDIRECT, 32);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, bufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, drawCount);
        m_target_segment.set(m_little_endian_long_layout, m_current_byte_offset + 16, bufferOffset);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 24,
                strideByteCount);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 28, 0);
        m_current_byte_offset += 32;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a Dispatch command (opcode 0x0020, ADR-0002 appendix A). The trailing
     * 4 padding bytes are written as zero explicitly so the output does not depend on
     * the allocator's zero-initialization.
     *
     * @param int groupCountX Workgroup count along X
     * @param int groupCountY Workgroup count along Y
     * @param int groupCountZ Workgroup count along Z
     */
    public void appendDispatch(int groupCountX, int groupCountY, int groupCountZ) {
        writeCommandHeader(CommandStreamOpcode.DISPATCH, 24);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, groupCountX);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, groupCountY);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 16, groupCountZ);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 20, 0);
        m_current_byte_offset += 24;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a BindComputePipeline command (opcode 0x0002). Pinned payload layout
     * (mirrored by the native CommandBufferRecorder): +0 pipelineSlot u32,
     * +4 reserved zero padding; command byteSize 16.
     *
     * @param int pipelineSlot Pipeline table slot to bind at the compute bind point
     */
    public void appendBindComputePipeline(int pipelineSlot) {
        writeCommandHeader(CommandStreamOpcode.BIND_COMPUTE_PIPELINE, 16);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8,
                pipelineSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, 0);
        m_current_byte_offset += 16;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a PushBufferDeviceAddress command (opcode 0x0008): the stream carries the
     * buffer SLOT and the native recorder resolves it to the actual device address at
     * load time (addresses only exist after materialization, so this keeps the bake
     * artifact pure data). Pinned payload layout: +0 bufferSlot u32,
     * +4 pushConstantByteOffset u32; command byteSize 16.
     *
     * @param int bufferSlot Buffer table slot whose device address to push
     * @param int pushConstantByteOffset Byte offset within the bound pipeline's push
     *        constant range receiving the 8-byte address
     */
    public void appendPushBufferDeviceAddress(int bufferSlot, int pushConstantByteOffset) {
        writeCommandHeader(CommandStreamOpcode.PUSH_BUFFER_DEVICE_ADDRESS, 16);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, bufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12,
                pushConstantByteOffset);
        m_current_byte_offset += 16;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a DispatchIndirect command (opcode 0x0021): the GPU reads the three
     * workgroup counts from the referenced buffer at execution time (the GPU-driven
     * shape — the CPU prerecords, the GPU decides the workload). Pinned payload
     * layout (mirrored by the native CommandBufferRecorder): +0 bufferSlot u32,
     * +4 reserved zero padding, +8 bufferOffset u64; command byteSize 24.
     *
     * @param int bufferSlot Buffer table slot holding the indirect arguments; the
     *        entry must carry the Indirect usage bit
     * @param long bufferOffset Byte offset of the arguments within the buffer; must be
     *        a multiple of 4
     */
    public void appendDispatchIndirect(int bufferSlot, long bufferOffset) {
        writeCommandHeader(CommandStreamOpcode.DISPATCH_INDIRECT, 24);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8, bufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, 0);
        m_target_segment.set(m_little_endian_long_layout, m_current_byte_offset + 16, bufferOffset);
        m_current_byte_offset += 24;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a CopyBuffer command (opcode 0x0040). Pinned payload layout (mirrored by
     * the native CommandBufferRecorder): +0 sourceBufferSlot u32,
     * +4 destinationBufferSlot u32, +8 sourceByteOffset u64,
     * +16 destinationByteOffset u64, +24 copyByteCount u64; command byteSize 40.
     *
     * @param int sourceBufferSlot Buffer table slot to copy from
     * @param int destinationBufferSlot Buffer table slot to copy into
     * @param long sourceByteOffset Byte offset within the source buffer
     * @param long destinationByteOffset Byte offset within the destination buffer
     * @param long copyByteCount Number of bytes to copy
     */
    public void appendCopyBuffer(int sourceBufferSlot, int destinationBufferSlot,
                                 long sourceByteOffset, long destinationByteOffset,
                                 long copyByteCount) {
        writeCommandHeader(CommandStreamOpcode.COPY_BUFFER, 40);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8,
                sourceBufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12,
                destinationBufferSlot);
        m_target_segment.set(m_little_endian_long_layout, m_current_byte_offset + 16,
                sourceByteOffset);
        m_target_segment.set(m_little_endian_long_layout, m_current_byte_offset + 24,
                destinationByteOffset);
        m_target_segment.set(m_little_endian_long_layout, m_current_byte_offset + 32,
                copyByteCount);
        m_current_byte_offset += 40;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends an ExecuteBarrierBatch command (opcode 0x0032). Pinned payload layout:
     * +0 barrierBatchSlot u32, +4 zero padding u32; command byteSize 16.
     *
     * @param int barrierBatchSlot The BarrierBatchTable slot to execute
     */
    public void appendExecuteBarrierBatch(int barrierBatchSlot) {
        writeCommandHeader(CommandStreamOpcode.EXECUTE_BARRIER_BATCH, 16);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 8,
                barrierBatchSlot);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 12, 0);
        m_current_byte_offset += 16;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a ClearColorImage command (opcode 0x0043). Pinned payload layout
     * (mirrored by the native CommandBufferRecorder): +0 imageSlot u32,
     * +4 imageLayoutValue u32, +8..+20 RGBA clear color f32, +24 aspectMaskValue u32,
     * +28 baseMipLevel u32, +32 mipLevelCount u32, +36 baseArrayLayer u32,
     * +40 arrayLayerCount u32, +44 reserved zero; command byteSize 56.
     *
     * @param int imageSlot Image table slot to clear
     * @param CommandStreamImageLayout imageLayout The layout the image is in when the
     *        clear executes (General or TransferDestination)
     * @param float clearRed Red clear component
     * @param float clearGreen Green clear component
     * @param float clearBlue Blue clear component
     * @param float clearAlpha Alpha clear component
     * @param int aspectMaskValue OR-mask of CommandStreamImageAspect bits
     * @param int baseMipLevel First mip level of the cleared range
     * @param int mipLevelCount Mip level count (CommandStreamBarrierBatchTableWriter
     *        .m_remaining_count for all remaining)
     * @param int baseArrayLayer First array layer of the cleared range
     * @param int arrayLayerCount Array layer count (m_remaining_count for all remaining)
     */
    public void appendClearColorImage(int imageSlot, CommandStreamImageLayout imageLayout,
                                      float clearRed, float clearGreen, float clearBlue,
                                      float clearAlpha, int aspectMaskValue,
                                      int baseMipLevel, int mipLevelCount,
                                      int baseArrayLayer, int arrayLayerCount) {
        writeCommandHeader(CommandStreamOpcode.CLEAR_COLOR_IMAGE, 56);
        long payloadOffset = m_current_byte_offset + 8;
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset, imageSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 4,
                imageLayout.rawImageLayoutValue());
        m_target_segment.set(m_little_endian_float_layout, payloadOffset + 8, clearRed);
        m_target_segment.set(m_little_endian_float_layout, payloadOffset + 12, clearGreen);
        m_target_segment.set(m_little_endian_float_layout, payloadOffset + 16, clearBlue);
        m_target_segment.set(m_little_endian_float_layout, payloadOffset + 20, clearAlpha);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 24, aspectMaskValue);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 28, baseMipLevel);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 32, mipLevelCount);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 36, baseArrayLayer);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 40, arrayLayerCount);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 44, 0);
        m_current_byte_offset += 56;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a CopyImageToBuffer command (opcode 0x0047, tightly packed region at
     * image origin). Pinned payload layout (mirrored by the native
     * CommandBufferRecorder): +0 imageSlot u32, +4 bufferSlot u32,
     * +8 imageLayoutValue u32, +12 aspectMaskValue u32, +16 mipLevel u32,
     * +20 baseArrayLayer u32, +24 arrayLayerCount u32, +28 reserved,
     * +32 bufferByteOffset u64, +40 copyWidth u32, +44 copyHeight u32,
     * +48 copyDepth u32, +52 reserved zero; command byteSize 64.
     *
     * @param int imageSlot Image table slot to copy from
     * @param int bufferSlot Buffer table slot to copy into
     * @param CommandStreamImageLayout imageLayout The layout the image is in when the
     *        copy executes (General or TransferSource)
     * @param int aspectMaskValue OR-mask of CommandStreamImageAspect bits
     * @param int mipLevel The mip level to copy
     * @param int baseArrayLayer First array layer to copy
     * @param int arrayLayerCount Array layer count; must be concrete (no sentinel)
     * @param long bufferByteOffset Byte offset within the destination buffer
     * @param int copyWidth Copied extent width in texels
     * @param int copyHeight Copied extent height in texels
     * @param int copyDepth Copied extent depth in texels
     */
    public void appendCopyImageToBuffer(int imageSlot, int bufferSlot,
                                        CommandStreamImageLayout imageLayout,
                                        int aspectMaskValue, int mipLevel,
                                        int baseArrayLayer, int arrayLayerCount,
                                        long bufferByteOffset, int copyWidth,
                                        int copyHeight, int copyDepth) {
        writeCommandHeader(CommandStreamOpcode.COPY_IMAGE_TO_BUFFER, 64);
        long payloadOffset = m_current_byte_offset + 8;
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset, imageSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 4, bufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 8,
                imageLayout.rawImageLayoutValue());
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 12, aspectMaskValue);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 16, mipLevel);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 20, baseArrayLayer);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 24, arrayLayerCount);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 28, 0);
        m_target_segment.set(m_little_endian_long_layout, payloadOffset + 32, bufferByteOffset);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 40, copyWidth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 44, copyHeight);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 48, copyDepth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 52, 0);
        m_current_byte_offset += 64;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a CopyBufferToImage command (opcode 0x0046, P24, tightly packed region at
     * image origin). Pinned payload layout (mirrored by the native CommandBufferRecorder):
     * +0 bufferSlot u32, +4 imageSlot u32, +8 imageLayoutValue u32, +12 aspectMaskValue
     * u32, +16 mipLevel u32, +20 baseArrayLayer u32, +24 arrayLayerCount u32, +28 reserved,
     * +32 bufferByteOffset u64, +40 copyWidth u32, +44 copyHeight u32, +48 copyDepth u32,
     * +52 reserved zero; command byteSize 64.
     *
     * @param int bufferSlot Buffer table slot to copy from
     * @param int imageSlot Image table slot to copy into
     * @param CommandStreamImageLayout imageLayout The layout the image is in when the copy
     *        executes (General or TransferDestination)
     * @param int aspectMaskValue OR-mask of CommandStreamImageAspect bits
     * @param int mipLevel The mip level to copy into
     * @param int baseArrayLayer First array layer to copy into
     * @param int arrayLayerCount Array layer count; must be concrete (no sentinel)
     * @param long bufferByteOffset Byte offset within the source buffer
     * @param int copyWidth Copied extent width in texels
     * @param int copyHeight Copied extent height in texels
     * @param int copyDepth Copied extent depth in texels
     */
    public void appendCopyBufferToImage(int bufferSlot, int imageSlot,
                                        CommandStreamImageLayout imageLayout,
                                        int aspectMaskValue, int mipLevel,
                                        int baseArrayLayer, int arrayLayerCount,
                                        long bufferByteOffset, int copyWidth,
                                        int copyHeight, int copyDepth) {
        writeCommandHeader(CommandStreamOpcode.COPY_BUFFER_TO_IMAGE, 64);
        long payloadOffset = m_current_byte_offset + 8;
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset, bufferSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 4, imageSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 8,
                imageLayout.rawImageLayoutValue());
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 12, aspectMaskValue);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 16, mipLevel);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 20, baseArrayLayer);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 24, arrayLayerCount);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 28, 0);
        m_target_segment.set(m_little_endian_long_layout, payloadOffset + 32, bufferByteOffset);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 40, copyWidth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 44, copyHeight);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 48, copyDepth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 52, 0);
        m_current_byte_offset += 64;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Appends a CopyImage command (opcode 0x0041). Both images must already be in the declared
     * layouts when the command executes. Pinned payload layout (mirrored by the native command
     * stream parser and dispatcher): +0 sourceImageSlot u32, +4 destinationImageSlot u32,
     * +8 sourceLayoutValue u32, +12 destinationLayoutValue u32, +16 aspectMaskValue u32,
     * +20 sourceMipLevel u32, +24 sourceBaseArrayLayer u32, +28 destinationMipLevel u32,
     * +32 destinationBaseArrayLayer u32, +36 arrayLayerCount u32, +40 copyWidth u32,
     * +44 copyHeight u32, +48 copyDepth u32, +52 reserved zero; command byteSize 64.
     *
     * @param int sourceImageSlot Image table slot to copy from
     * @param int destinationImageSlot Image table slot to copy into
     * @param CommandStreamImageLayout sourceLayout Layout the source is in when it is read
     * @param CommandStreamImageLayout destinationLayout Layout the destination is in when it is
     *        written
     * @param int aspectMaskValue OR-mask of CommandStreamImageAspect bits
     * @param int sourceMipLevel Mip level read from the source
     * @param int sourceBaseArrayLayer First array layer read from the source
     * @param int destinationMipLevel Mip level written in the destination
     * @param int destinationBaseArrayLayer First array layer written in the destination
     * @param int arrayLayerCount Array layer count; must be concrete (no sentinel)
     * @param int copyWidth Copied extent width in texels
     * @param int copyHeight Copied extent height in texels
     * @param int copyDepth Copied extent depth in texels
     */
    public void appendCopyImage(int sourceImageSlot, int destinationImageSlot,
                                CommandStreamImageLayout sourceLayout,
                                CommandStreamImageLayout destinationLayout, int aspectMaskValue,
                                int sourceMipLevel, int sourceBaseArrayLayer,
                                int destinationMipLevel, int destinationBaseArrayLayer,
                                int arrayLayerCount, int copyWidth, int copyHeight,
                                int copyDepth) {
        writeCommandHeader(CommandStreamOpcode.COPY_IMAGE, 64);
        long payloadOffset = m_current_byte_offset + 8;
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset, sourceImageSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 4,
                destinationImageSlot);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 8,
                sourceLayout.rawImageLayoutValue());
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 12,
                destinationLayout.rawImageLayoutValue());
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 16, aspectMaskValue);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 20, sourceMipLevel);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 24,
                sourceBaseArrayLayer);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 28,
                destinationMipLevel);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 32,
                destinationBaseArrayLayer);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 36, arrayLayerCount);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 40, copyWidth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 44, copyHeight);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 48, copyDepth);
        m_target_segment.set(m_little_endian_integer_layout, payloadOffset + 52, 0);
        m_current_byte_offset += 64;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Writes the 32-byte stream header (magic, version, laneIndex, commandCount,
     * totalByteSize, graphHash) and seals the writer.
     *
     * @return long The total byte size of the finished stream (header included)
     * @throws IllegalStateException When finish() was already called
     */
    public long finish() {
        if (m_is_finished) {
            throw new IllegalStateException("CommandStreamWriter.finish() called twice");
        }
        m_is_finished = true;

        for (int magicByteIndex = 0; magicByteIndex < 4; ++magicByteIndex) {
            m_target_segment.set(ValueLayout.JAVA_BYTE, magicByteIndex,
                    CommandStreamFormat.m_expected_magic_bytes[magicByteIndex]);
        }
        m_target_segment.set(m_little_endian_short_layout, 4, CommandStreamFormat.m_current_version_major);
        m_target_segment.set(m_little_endian_short_layout, 6, CommandStreamFormat.m_current_version_minor);
        m_target_segment.set(m_little_endian_integer_layout, 8, m_lane_index);
        m_target_segment.set(m_little_endian_integer_layout, 12, m_command_count);
        m_target_segment.set(m_little_endian_long_layout, 16, m_current_byte_offset);
        m_target_segment.set(m_little_endian_long_layout, 24, m_graph_hash);
        return m_current_byte_offset;
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Writes one 8-byte command header (opcode, zero reserved flags, byteSize) at the
     * current offset and counts the command; the caller then writes the payload.
     *
     * @param CommandStreamOpcode opcode The command's opcode
     * @param int commandByteSize Total command size including this header; must be a
     *        multiple of 8 (ADR-0002 D1)
     * @throws IllegalStateException When the writer is already finished
     */
    private void writeCommandHeader(CommandStreamOpcode opcode, int commandByteSize) {
        if (m_is_finished) {
            throw new IllegalStateException(
                    "CommandStreamWriter: append after finish() on lane " + m_lane_index);
        }
        m_target_segment.set(m_little_endian_short_layout, m_current_byte_offset,
                (short) opcode.rawOpcodeValue());
        m_target_segment.set(m_little_endian_short_layout, m_current_byte_offset + 2, (short) 0);
        m_target_segment.set(m_little_endian_integer_layout, m_current_byte_offset + 4, commandByteSize);
        ++m_command_count;
    }
}
