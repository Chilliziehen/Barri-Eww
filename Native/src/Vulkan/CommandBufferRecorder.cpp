#include "BarriEww/Vulkan/CommandBufferRecorder.hpp"

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <optional>
#include <vector>

#include "BarriEww/CommandStream/CommandStreamBufferBarrierRecord.hpp"
#include "BarriEww/CommandStream/CommandStreamBufferUsage.hpp"
#include "BarriEww/CommandStream/CommandStreamImageAspect.hpp"
#include "BarriEww/CommandStream/CommandStreamImageBarrierRecord.hpp"
#include "BarriEww/CommandStream/CommandStreamImageFormat.hpp"
#include "BarriEww/CommandStream/CommandStreamImageLayout.hpp"
#include "BarriEww/CommandStream/CommandStreamBarrierBatchTableView.hpp"
#include "BarriEww/CommandStream/CommandStreamOpcode.hpp"
#include "BarriEww/Vulkan/VulkanBufferTable.hpp"
#include "BarriEww/Vulkan/VulkanFormatMapping.hpp"
#include "BarriEww/CommandStream/CommandStreamRenderingTemplateTableView.hpp"
#include "BarriEww/Vulkan/VulkanGraphicsPipelineTable.hpp"
#include "BarriEww/Vulkan/VulkanImageTable.hpp"
#include "BarriEww/Vulkan/VulkanImageViewTable.hpp"
#include "BarriEww/Vulkan/VulkanPipelineTable.hpp"

namespace BarriEww {

namespace {

/** Reads one little-endian value out of a payload span (offsets are payload-relative). */
template <typename ValueType>
ValueType readPayloadValue(std::span<const std::byte> payloadBytes, std::size_t byteOffset) {
    ValueType value{};
    std::memcpy(&value, payloadBytes.data() + byteOffset, sizeof value);
    return value;
}

/** Whether a sync2 mask only uses bits the legacy sync1 calls can express (bit 0..31). */
bool isLegacyMappableMask(std::uint64_t synchronizationMask) {
    return (synchronizationMask >> 32u) == 0u;
}

} // namespace

/*
 * Recording walk (ADR-0003 D2). Algorithm principle: the stream is already flat,
 * barrier-resolved and validated, so recording is a single linear translation pass —
 * one opcode dispatch per command, emitting the corresponding vkCmd* into the target
 * buffer. The only checks performed are the ones that REQUIRE the materialized table
 * (slot bounds, bound-ness, copy ranges), because this pass is the first time payloads
 * are decoded next to the table (ADR-0002 D5: validation stays load-time; the recorded
 * buffer is then trusted every frame).
 *
 * Pseudocode (complete semantics):
 *   record(commandBuffer, streamView, recordingInputs {bufferTable, ...}):
 *     vkBeginCommandBuffer(commandBuffer, no one-time flags)   // reusable (ADR-0003 D1)
 *     for commandIndex, command in enumerate(streamView):
 *       switch command.opcode:
 *         case CopyBuffer:
 *           (sourceSlot, destinationSlot, sourceOffset,
 *            destinationOffset, byteCount) <- decode pinned payload layout
 *           if either slot >= bufferTable.slotCount        -> BufferSlotOutOfRange
 *           if either slot is unbound (imported, v0.1)     -> UnboundImportedBuffer
 *           if offset + byteCount > slot.byteSize (either) -> CopyRangeOutOfBounds
 *           vkCmdCopyBuffer(commandBuffer, source, destination, one region)
 *         case ExecuteBarrierBatch:
 *           batchSlot <- decode payload
 *           if no barrier table provided                   -> MissingBarrierBatchTable
 *           if batchSlot >= table.batchCount               -> BarrierBatchSlotOutOfRange
 *           // Legacy sync1 mapping (sync2 bit values below bit 32 equal the sync1
 *           // bits by design; per-call stage masks are the OR of the per-barrier
 *           // sync2 stage masks — coarser but correct):
 *           for each global/buffer record of the batch:
 *             if any mask uses bits above bit 31           -> UnmappableSynchronizationScope
 *             OR stages into call-level source/destination masks
 *             buffer records: resolve slot (bounds/bound/range checks as above,
 *                             range error -> BarrierRangeOutOfBounds)
 *           vkCmdPipelineBarrier(commandBuffer, orSourceStages, orDestinationStages,
 *                                0, globals, bufferBarriers, no image barriers)
 *         case BindComputePipeline:
 *           slot checks against pipelineTable              -> Missing.../PipelineSlotOutOfRange
 *           vkCmdBindPipeline(COMPUTE); remember the slot's layout and push range
 *         case PushBufferDeviceAddress:
 *           requires a bound pipeline (push constants target the MOST RECENTLY bound
 *           pipeline; its layout, declared range and stage flags — compute, or
 *           vertex+fragment per §9.14)                     -> NoBoundComputePipeline
 *           buffer slot checks; slot.deviceAddress != 0    -> MissingBufferDeviceAddress
 *           pushOffset + 8 within declared push range      -> PushConstantRangeExceeded
 *           vkCmdPushConstants(targetLayout, targetStages, offset, 8, &resolvedAddress)
 *           // The stream carries the SLOT; the address exists only after
 *           // materialization, so it is baked here at record time (load path).
 *         case Dispatch:
 *           requires a bound compute pipeline              -> NoBoundComputePipeline
 *           vkCmdDispatch(x, y, z)
 *         case DispatchIndirect:
 *           requires a bound compute pipeline              -> NoBoundComputePipeline
 *           buffer slot checks (bounds/bound as above)
 *           buffer must carry the Indirect usage bit       -> MissingIndirectUsage
 *           offset % 4 == 0                                -> MisalignedIndirectOffset
 *           offset + 12 within the buffer                  -> IndirectArgumentsOutOfBounds
 *           vkCmdDispatchIndirect(buffer, offset)
 *           // The GPU decides the workload at execution time; the CPU prerecorded
 *           // everything (the GPU-driven shape of ADR-0001).
 *         case ClearColorImage:
 *           image table present, slot bound; layout assigned; aspect usable;
 *           subresource range inside the image             -> ImageSubresourceOutOfRange
 *           vkCmdClearColorImage(image, mappedLayout, color, one range)
 *         case CopyImageToBuffer:
 *           image and buffer slot checks as above; layout/aspect as above;
 *           mip level and layer range inside the image, extent inside the mip
 *                                                          -> ImageSubresourceOutOfRange
 *           bufferOffset + texelSize * extent * layers within the buffer
 *                                                          -> CopyRangeOutOfBounds
 *           vkCmdCopyImageToBuffer(image, mappedLayout, buffer, one tightly packed region)
 *         case BeginRendering:
 *           template table present, slot in range; no scope already open
 *                                                          -> NestedRenderingScope
 *           resolve each attachment through the image view table (present, slot in
 *           range); build VkRenderingInfo from the template record
 *           vkCmdBeginRendering; remember the open template slot
 *         case EndRendering:
 *           a scope must be open                           -> RenderingScopeNotOpen
 *           vkCmdEndRendering
 *         case BindGraphicsPipeline / SetViewport / SetScissor / Draw:
 *           all four require an open rendering scope       -> GraphicsCommandOutsideRenderingScope
 *         case BindGraphicsPipeline:
 *           graphics table present, slot in range
 *           pipeline attachment formats must match the open scope's template
 *           (count and per-attachment format resolved through the image view
 *           table — the §9.11 record-time cross-table check)
 *                                                          -> AttachmentFormatMismatch
 *           vkCmdBindPipeline(GRAPHICS); remember the slot's layout and push range
 *         case SetViewport:  vkCmdSetViewport(decoded VkViewport)
 *         case SetScissor:   vkCmdSetScissor(decoded VkRect2D)
 *         case Draw:
 *           requires a bound graphics pipeline             -> NoBoundGraphicsPipeline
 *           requires viewport and scissor both set         -> ViewportOrScissorNotSet
 *           vkCmdDraw(vertexCount, instanceCount, firstVertex, firstInstance)
 *         case DrawIndirect:
 *           same scope/pipeline/viewport preconditions as Draw
 *           v0.1: drawCount == 1                           -> UnsupportedIndirectDrawCount
 *           v0.1: strideByteCount == 16                    -> InvalidIndirectDrawStride
 *           buffer slot checks (bounds/bound as above)
 *           buffer must carry the Indirect usage bit       -> MissingIndirectUsage
 *           offset % 4 == 0                                -> MisalignedIndirectOffset
 *           offset + drawCount * 16 within the buffer      -> IndirectArgumentsOutOfBounds
 *           vkCmdDrawIndirect(buffer, offset, drawCount, stride)
 *           // The GPU decides the workload at execution time; the CPU prerecorded
 *           // everything (the GPU-driven shape of ADR-0001).
 *         default                                          -> UnsupportedOpcode
 *     vkEndCommandBuffer(commandBuffer)
 */
std::expected<void, CommandBufferRecordingFailure>
CommandBufferRecorder::record(VkCommandBuffer commandBuffer,
                              const CommandStreamView& streamView,
                              const CommandBufferRecordingInputs& recordingInputs) {
    using enum CommandBufferRecordingError;

    constexpr std::uint32_t noCommandIndex = UINT32_MAX;
    const auto fail = [](CommandBufferRecordingError error, std::uint32_t commandIndex,
                         VkResult vulkanResult) {
        return std::unexpected(CommandBufferRecordingFailure{
            error, commandIndex, static_cast<std::int32_t>(vulkanResult)});
    };

    // Unpack the bundled inputs into the names the walk below uses. bufferTable is
    // required (almost every command may reference a buffer); the rest stay optional
    // pointers checked at their use sites (the matching Missing...Table errors).
    if (recordingInputs.bufferTable == nullptr) {
        return fail(MissingBufferTable, noCommandIndex, VK_SUCCESS);
    }
    const VulkanBufferTable& bufferTable = *recordingInputs.bufferTable;
    const CommandStreamBarrierBatchTableView* barrierBatchTableView =
        recordingInputs.barrierBatchTableView;
    const VulkanPipelineTable* pipelineTable = recordingInputs.pipelineTable;
    const VulkanImageTable* imageTable = recordingInputs.imageTable;
    const VulkanImageViewTable* imageViewTable = recordingInputs.imageViewTable;
    const CommandStreamRenderingTemplateTableView* renderingTemplateTableView =
        recordingInputs.renderingTemplateTableView;
    const VulkanGraphicsPipelineTable* graphicsPipelineTable =
        recordingInputs.graphicsPipelineTable;

    VkCommandBufferBeginInfo commandBufferBeginInfo{};
    commandBufferBeginInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    VkResult vulkanResult = vkBeginCommandBuffer(commandBuffer, &commandBufferBeginInfo);
    if (vulkanResult != VK_SUCCESS) {
        return fail(CommandBufferBeginFailed, noCommandIndex, vulkanResult);
    }

    // Recording-walk pipeline state: which compute/graphics pipeline is currently
    // bound, plus the graphics-side state the §9.11 recording rules track (open scope +
    // its template, dynamic viewport/scissor set). Push constants target the MOST
    // RECENTLY bound pipeline (§9.11: pushes land in the bound pipeline's declared
    // range), so each bind updates the shared push target below — the layout, the
    // declared range and the stage flags the layout's range was created with (compute,
    // or vertex+fragment per §9.14).
    bool hasBoundComputePipeline = false;
    bool hasOpenRenderingScope = false;
    VkPipelineLayout pushTargetPipelineLayout = VK_NULL_HANDLE;
    VkShaderStageFlags pushTargetStageFlags = 0;
    std::uint32_t boundPushConstantByteSize = 0;
    std::uint32_t openRenderingTemplateSlot = 0;
    bool hasBoundGraphicsPipeline = false;
    bool hasSetViewport = false;
    bool hasSetScissor = false;

    std::uint32_t commandIndex = 0;
    for (const CommandStreamView::CommandRecord commandRecord : streamView) {
        switch (commandRecord.opcode) {
            case CommandStreamOpcode::CopyBuffer: {
                // Pinned CopyBuffer payload layout (mirrored by the Java
                // CommandStreamWriter.appendCopyBuffer).
                const auto sourceBufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto destinationBufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto sourceByteOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 8u);
                const auto destinationByteOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 16u);
                const auto copyByteCount =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 24u);

                if (sourceBufferSlot >= bufferTable.slotCount()
                    || destinationBufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& sourceSlot =
                    bufferTable.slot(sourceBufferSlot);
                const VulkanBufferTable::BufferSlot& destinationSlot =
                    bufferTable.slot(destinationBufferSlot);
                if (!sourceSlot.isBound || !destinationSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if (sourceByteOffset + copyByteCount > sourceSlot.byteSize
                    || destinationByteOffset + copyByteCount > destinationSlot.byteSize) {
                    return fail(CopyRangeOutOfBounds, commandIndex, VK_SUCCESS);
                }

                VkBufferCopy bufferCopyRegion{};
                bufferCopyRegion.srcOffset = sourceByteOffset;
                bufferCopyRegion.dstOffset = destinationByteOffset;
                bufferCopyRegion.size = copyByteCount;
                vkCmdCopyBuffer(commandBuffer, sourceSlot.buffer, destinationSlot.buffer,
                                1u, &bufferCopyRegion);
                break;
            }
            case CommandStreamOpcode::ExecuteBarrierBatch: {
                const auto barrierBatchSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                if (barrierBatchTableView == nullptr) {
                    return fail(MissingBarrierBatchTable, commandIndex, VK_SUCCESS);
                }
                if (barrierBatchSlot >= barrierBatchTableView->batchCount()) {
                    return fail(BarrierBatchSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const CommandStreamBarrierBatchRecord batchRecord =
                    barrierBatchTableView->batch(barrierBatchSlot);

                VkPipelineStageFlags callSourceStageMask = 0;
                VkPipelineStageFlags callDestinationStageMask = 0;
                std::vector<VkMemoryBarrier> globalBarriers;
                globalBarriers.reserve(batchRecord.globalBarrierCount);
                std::vector<VkBufferMemoryBarrier> bufferBarriers;
                bufferBarriers.reserve(batchRecord.bufferBarrierCount);

                for (std::uint32_t barrierIndex = 0;
                     barrierIndex < batchRecord.globalBarrierCount; ++barrierIndex) {
                    const CommandStreamGlobalBarrierRecord globalRecord =
                        barrierBatchTableView->globalBarrier(barrierBatchSlot, barrierIndex);
                    if (!isLegacyMappableMask(globalRecord.sourceStageMask)
                        || !isLegacyMappableMask(globalRecord.sourceAccessMask)
                        || !isLegacyMappableMask(globalRecord.destinationStageMask)
                        || !isLegacyMappableMask(globalRecord.destinationAccessMask)) {
                        return fail(UnmappableSynchronizationScope, commandIndex, VK_SUCCESS);
                    }
                    callSourceStageMask |=
                        static_cast<VkPipelineStageFlags>(globalRecord.sourceStageMask);
                    callDestinationStageMask |=
                        static_cast<VkPipelineStageFlags>(globalRecord.destinationStageMask);
                    VkMemoryBarrier globalBarrier{};
                    globalBarrier.sType = VK_STRUCTURE_TYPE_MEMORY_BARRIER;
                    globalBarrier.srcAccessMask =
                        static_cast<VkAccessFlags>(globalRecord.sourceAccessMask);
                    globalBarrier.dstAccessMask =
                        static_cast<VkAccessFlags>(globalRecord.destinationAccessMask);
                    globalBarriers.push_back(globalBarrier);
                }

                for (std::uint32_t barrierIndex = 0;
                     barrierIndex < batchRecord.bufferBarrierCount; ++barrierIndex) {
                    const CommandStreamBufferBarrierRecord bufferRecord =
                        barrierBatchTableView->bufferBarrier(barrierBatchSlot, barrierIndex);
                    if (!isLegacyMappableMask(bufferRecord.sourceStageMask)
                        || !isLegacyMappableMask(bufferRecord.sourceAccessMask)
                        || !isLegacyMappableMask(bufferRecord.destinationStageMask)
                        || !isLegacyMappableMask(bufferRecord.destinationAccessMask)) {
                        return fail(UnmappableSynchronizationScope, commandIndex, VK_SUCCESS);
                    }
                    if (bufferRecord.bufferSlot >= bufferTable.slotCount()) {
                        return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                    }
                    const VulkanBufferTable::BufferSlot& barrierTargetSlot =
                        bufferTable.slot(bufferRecord.bufferSlot);
                    if (!barrierTargetSlot.isBound) {
                        return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                    }
                    const bool isWholeSize = bufferRecord.byteCount
                                             == CommandStreamBufferBarrierRecord::s_wholeByteCount;
                    if (isWholeSize
                            ? bufferRecord.byteOffset >= barrierTargetSlot.byteSize
                            : bufferRecord.byteOffset + bufferRecord.byteCount
                                  > barrierTargetSlot.byteSize) {
                        return fail(BarrierRangeOutOfBounds, commandIndex, VK_SUCCESS);
                    }

                    callSourceStageMask |=
                        static_cast<VkPipelineStageFlags>(bufferRecord.sourceStageMask);
                    callDestinationStageMask |=
                        static_cast<VkPipelineStageFlags>(bufferRecord.destinationStageMask);
                    VkBufferMemoryBarrier bufferBarrier{};
                    bufferBarrier.sType = VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER;
                    bufferBarrier.srcAccessMask =
                        static_cast<VkAccessFlags>(bufferRecord.sourceAccessMask);
                    bufferBarrier.dstAccessMask =
                        static_cast<VkAccessFlags>(bufferRecord.destinationAccessMask);
                    bufferBarrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                    bufferBarrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                    bufferBarrier.buffer = barrierTargetSlot.buffer;
                    bufferBarrier.offset = bufferRecord.byteOffset;
                    bufferBarrier.size = isWholeSize ? VK_WHOLE_SIZE : bufferRecord.byteCount;
                    bufferBarriers.push_back(bufferBarrier);
                }

                std::vector<VkImageMemoryBarrier> imageBarriers;
                imageBarriers.reserve(batchRecord.imageBarrierCount);
                for (std::uint32_t barrierIndex = 0;
                     barrierIndex < batchRecord.imageBarrierCount; ++barrierIndex) {
                    const CommandStreamImageBarrierRecord imageRecord =
                        barrierBatchTableView->imageBarrier(barrierBatchSlot, barrierIndex);
                    if (!isLegacyMappableMask(imageRecord.sourceStageMask)
                        || !isLegacyMappableMask(imageRecord.sourceAccessMask)
                        || !isLegacyMappableMask(imageRecord.destinationStageMask)
                        || !isLegacyMappableMask(imageRecord.destinationAccessMask)) {
                        return fail(UnmappableSynchronizationScope, commandIndex, VK_SUCCESS);
                    }
                    if (imageTable == nullptr) {
                        return fail(MissingImageTable, commandIndex, VK_SUCCESS);
                    }
                    if (imageRecord.imageSlot >= imageTable->slotCount()) {
                        return fail(ImageSlotOutOfRange, commandIndex, VK_SUCCESS);
                    }
                    const VulkanImageTable::ImageSlot& barrierImageSlot =
                        imageTable->slot(imageRecord.imageSlot);
                    if (!barrierImageSlot.isBound) {
                        return fail(UnboundImportedImage, commandIndex, VK_SUCCESS);
                    }

                    callSourceStageMask |=
                        static_cast<VkPipelineStageFlags>(imageRecord.sourceStageMask);
                    callDestinationStageMask |=
                        static_cast<VkPipelineStageFlags>(imageRecord.destinationStageMask);
                    VkImageMemoryBarrier imageBarrier{};
                    imageBarrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
                    imageBarrier.srcAccessMask =
                        static_cast<VkAccessFlags>(imageRecord.sourceAccessMask);
                    imageBarrier.dstAccessMask =
                        static_cast<VkAccessFlags>(imageRecord.destinationAccessMask);
                    imageBarrier.oldLayout = mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(imageRecord.oldLayoutValue));
                    imageBarrier.newLayout = mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(imageRecord.newLayoutValue));
                    imageBarrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                    imageBarrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                    imageBarrier.image = barrierImageSlot.image;
                    imageBarrier.subresourceRange.aspectMask =
                        mapCommandStreamImageAspectMask(imageRecord.aspectMaskValue);
                    imageBarrier.subresourceRange.baseMipLevel = imageRecord.baseMipLevel;
                    imageBarrier.subresourceRange.levelCount =
                        imageRecord.mipLevelCount
                                == CommandStreamImageBarrierRecord::s_remainingCount
                            ? VK_REMAINING_MIP_LEVELS
                            : imageRecord.mipLevelCount;
                    imageBarrier.subresourceRange.baseArrayLayer = imageRecord.baseArrayLayer;
                    imageBarrier.subresourceRange.layerCount =
                        imageRecord.arrayLayerCount
                                == CommandStreamImageBarrierRecord::s_remainingCount
                            ? VK_REMAINING_ARRAY_LAYERS
                            : imageRecord.arrayLayerCount;
                    imageBarriers.push_back(imageBarrier);
                }

                vkCmdPipelineBarrier(
                    commandBuffer, callSourceStageMask, callDestinationStageMask, 0u,
                    static_cast<std::uint32_t>(globalBarriers.size()), globalBarriers.data(),
                    static_cast<std::uint32_t>(bufferBarriers.size()), bufferBarriers.data(),
                    static_cast<std::uint32_t>(imageBarriers.size()), imageBarriers.data());
                break;
            }
            case CommandStreamOpcode::BindComputePipeline: {
                const auto pipelineSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                if (pipelineTable == nullptr) {
                    return fail(MissingPipelineTable, commandIndex, VK_SUCCESS);
                }
                if (pipelineSlot >= pipelineTable->slotCount()) {
                    return fail(PipelineSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanPipelineTable::PipelineSlot& boundSlot =
                    pipelineTable->slot(pipelineSlot);
                vkCmdBindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                                  boundSlot.pipeline);
                hasBoundComputePipeline = true;
                pushTargetPipelineLayout = boundSlot.pipelineLayout;
                pushTargetStageFlags = VK_SHADER_STAGE_COMPUTE_BIT;
                boundPushConstantByteSize = boundSlot.pushConstantByteSize;
                break;
            }
            case CommandStreamOpcode::PushBufferDeviceAddress: {
                // Pinned payload: +0 bufferSlot u32, +4 pushConstantByteOffset u32.
                const auto bufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto pushConstantByteOffset =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                if (pushTargetPipelineLayout == VK_NULL_HANDLE) {
                    return fail(NoBoundComputePipeline, commandIndex, VK_SUCCESS);
                }
                if (bufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& addressedSlot =
                    bufferTable.slot(bufferSlot);
                if (!addressedSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if (addressedSlot.deviceAddress == 0u) {
                    return fail(MissingBufferDeviceAddress, commandIndex, VK_SUCCESS);
                }
                if (pushConstantByteOffset + sizeof(VkDeviceAddress)
                    > boundPushConstantByteSize) {
                    return fail(PushConstantRangeExceeded, commandIndex, VK_SUCCESS);
                }
                // The address exists only after materialization; baking it here keeps
                // the stream pure data (slot indirection) while the prerecorded buffer
                // carries the resolved value (ADR-0003: decided at load, not per frame).
                vkCmdPushConstants(commandBuffer, pushTargetPipelineLayout,
                                   pushTargetStageFlags, pushConstantByteOffset,
                                   sizeof(VkDeviceAddress), &addressedSlot.deviceAddress);
                break;
            }
            case CommandStreamOpcode::Dispatch: {
                const auto groupCountX =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto groupCountY =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto groupCountZ =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 8u);
                if (!hasBoundComputePipeline) {
                    return fail(NoBoundComputePipeline, commandIndex, VK_SUCCESS);
                }
                vkCmdDispatch(commandBuffer, groupCountX, groupCountY, groupCountZ);
                break;
            }
            case CommandStreamOpcode::DispatchIndirect: {
                // Pinned payload: +0 bufferSlot u32, +4 reserved, +8 bufferOffset u64.
                const auto bufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto bufferOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 8u);
                if (!hasBoundComputePipeline) {
                    return fail(NoBoundComputePipeline, commandIndex, VK_SUCCESS);
                }
                if (bufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& argumentsSlot =
                    bufferTable.slot(bufferSlot);
                if (!argumentsSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if ((argumentsSlot.neutralUsageFlags
                     & static_cast<std::uint32_t>(CommandStreamBufferUsage::Indirect))
                    == 0u) {
                    return fail(MissingIndirectUsage, commandIndex, VK_SUCCESS);
                }
                if (bufferOffset % 4u != 0u) {
                    return fail(MisalignedIndirectOffset, commandIndex, VK_SUCCESS);
                }
                // VkDispatchIndirectCommand is three u32 workgroup counts (12 bytes).
                if (bufferOffset + 12u > argumentsSlot.byteSize) {
                    return fail(IndirectArgumentsOutOfBounds, commandIndex, VK_SUCCESS);
                }
                vkCmdDispatchIndirect(commandBuffer, argumentsSlot.buffer, bufferOffset);
                break;
            }
            case CommandStreamOpcode::ClearColorImage: {
                // Pinned payload: imageSlot, layout, RGBA floats, aspect, subresource.
                const auto imageSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto imageLayoutValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto aspectMaskValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 24u);
                const auto baseMipLevel =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 28u);
                const auto mipLevelCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 32u);
                const auto baseArrayLayer =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 36u);
                const auto arrayLayerCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 40u);

                if (imageTable == nullptr) {
                    return fail(MissingImageTable, commandIndex, VK_SUCCESS);
                }
                if (imageSlot >= imageTable->slotCount()) {
                    return fail(ImageSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanImageTable::ImageSlot& clearTargetSlot = imageTable->slot(imageSlot);
                if (!clearTargetSlot.isBound) {
                    return fail(UnboundImportedImage, commandIndex, VK_SUCCESS);
                }
                if (!isAssignedCommandStreamImageLayout(imageLayoutValue)) {
                    return fail(UnknownImageLayoutValue, commandIndex, VK_SUCCESS);
                }
                if (!isUsableCommandStreamImageAspectMask(aspectMaskValue)) {
                    return fail(UnknownImageAspectMask, commandIndex, VK_SUCCESS);
                }
                constexpr std::uint32_t remainingCount =
                    CommandStreamImageBarrierRecord::s_remainingCount;
                const auto& imageDescription = clearTargetSlot.description;
                if (mipLevelCount == 0u || arrayLayerCount == 0u
                    || baseMipLevel >= imageDescription.mipLevelCount
                    || baseArrayLayer >= imageDescription.arrayLayerCount
                    || (mipLevelCount != remainingCount
                        && baseMipLevel + mipLevelCount > imageDescription.mipLevelCount)
                    || (arrayLayerCount != remainingCount
                        && baseArrayLayer + arrayLayerCount
                               > imageDescription.arrayLayerCount)) {
                    return fail(ImageSubresourceOutOfRange, commandIndex, VK_SUCCESS);
                }

                VkClearColorValue clearColorValue{};
                clearColorValue.float32[0] =
                    readPayloadValue<float>(commandRecord.payloadBytes, 8u);
                clearColorValue.float32[1] =
                    readPayloadValue<float>(commandRecord.payloadBytes, 12u);
                clearColorValue.float32[2] =
                    readPayloadValue<float>(commandRecord.payloadBytes, 16u);
                clearColorValue.float32[3] =
                    readPayloadValue<float>(commandRecord.payloadBytes, 20u);
                VkImageSubresourceRange subresourceRange{};
                subresourceRange.aspectMask =
                    mapCommandStreamImageAspectMask(aspectMaskValue);
                subresourceRange.baseMipLevel = baseMipLevel;
                subresourceRange.levelCount = mipLevelCount == remainingCount
                                                  ? VK_REMAINING_MIP_LEVELS
                                                  : mipLevelCount;
                subresourceRange.baseArrayLayer = baseArrayLayer;
                subresourceRange.layerCount = arrayLayerCount == remainingCount
                                                  ? VK_REMAINING_ARRAY_LAYERS
                                                  : arrayLayerCount;
                vkCmdClearColorImage(
                    commandBuffer, clearTargetSlot.image,
                    mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(imageLayoutValue)),
                    &clearColorValue, 1u, &subresourceRange);
                break;
            }
            case CommandStreamOpcode::CopyBufferToImage: {
                // Pinned payload (P24): bufferSlot, imageSlot, layout, aspect, mip, layers,
                // bufferOffset, tightly packed extent. Mirror of CopyImageToBuffer with the
                // source/destination roles reversed (buffer -> image).
                const auto bufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto imageSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto imageLayoutValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 8u);
                const auto aspectMaskValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 12u);
                const auto mipLevel =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 16u);
                const auto baseArrayLayer =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 20u);
                const auto arrayLayerCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 24u);
                const auto bufferByteOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 32u);
                const auto copyWidth =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 40u);
                const auto copyHeight =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 44u);
                const auto copyDepth =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 48u);

                if (imageTable == nullptr) {
                    return fail(MissingImageTable, commandIndex, VK_SUCCESS);
                }
                if (imageSlot >= imageTable->slotCount()) {
                    return fail(ImageSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanImageTable::ImageSlot& copyTargetImageSlot =
                    imageTable->slot(imageSlot);
                if (!copyTargetImageSlot.isBound) {
                    return fail(UnboundImportedImage, commandIndex, VK_SUCCESS);
                }
                if (bufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& copySourceBufferSlot =
                    bufferTable.slot(bufferSlot);
                if (!copySourceBufferSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if (!isAssignedCommandStreamImageLayout(imageLayoutValue)) {
                    return fail(UnknownImageLayoutValue, commandIndex, VK_SUCCESS);
                }
                if (!isUsableCommandStreamImageAspectMask(aspectMaskValue)) {
                    return fail(UnknownImageAspectMask, commandIndex, VK_SUCCESS);
                }

                const auto& targetImageDescription = copyTargetImageSlot.description;
                const std::uint32_t targetMipWidth =
                    std::max(1u, targetImageDescription.width >> mipLevel);
                const std::uint32_t targetMipHeight =
                    std::max(1u, targetImageDescription.height >> mipLevel);
                const std::uint32_t targetMipDepth =
                    std::max(1u, targetImageDescription.depth >> mipLevel);
                if (mipLevel >= targetImageDescription.mipLevelCount || arrayLayerCount == 0u
                    || baseArrayLayer + arrayLayerCount
                           > targetImageDescription.arrayLayerCount
                    || copyWidth == 0u || copyHeight == 0u || copyDepth == 0u
                    || copyWidth > targetMipWidth || copyHeight > targetMipHeight
                    || copyDepth > targetMipDepth) {
                    return fail(ImageSubresourceOutOfRange, commandIndex, VK_SUCCESS);
                }
                const std::uint64_t copyByteCount =
                    static_cast<std::uint64_t>(commandStreamImageFormatTexelByteSize(
                        static_cast<CommandStreamImageFormat>(
                            targetImageDescription.formatValue)))
                    * copyWidth * copyHeight * copyDepth * arrayLayerCount;
                if (bufferByteOffset + copyByteCount > copySourceBufferSlot.byteSize) {
                    return fail(CopyRangeOutOfBounds, commandIndex, VK_SUCCESS);
                }

                VkBufferImageCopy copyRegion{};
                copyRegion.bufferOffset = bufferByteOffset;
                copyRegion.bufferRowLength = 0u;   // tightly packed
                copyRegion.bufferImageHeight = 0u; // tightly packed
                copyRegion.imageSubresource.aspectMask =
                    mapCommandStreamImageAspectMask(aspectMaskValue);
                copyRegion.imageSubresource.mipLevel = mipLevel;
                copyRegion.imageSubresource.baseArrayLayer = baseArrayLayer;
                copyRegion.imageSubresource.layerCount = arrayLayerCount;
                copyRegion.imageExtent = VkExtent3D{copyWidth, copyHeight, copyDepth};
                vkCmdCopyBufferToImage(
                    commandBuffer, copySourceBufferSlot.buffer, copyTargetImageSlot.image,
                    mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(imageLayoutValue)),
                    1u, &copyRegion);
                break;
            }
            case CommandStreamOpcode::CopyImageToBuffer: {
                // Pinned payload: imageSlot, bufferSlot, layout, aspect, mip, layers,
                // bufferOffset, tightly packed extent.
                const auto imageSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto bufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto imageLayoutValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 8u);
                const auto aspectMaskValue =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 12u);
                const auto mipLevel =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 16u);
                const auto baseArrayLayer =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 20u);
                const auto arrayLayerCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 24u);
                const auto bufferByteOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 32u);
                const auto copyWidth =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 40u);
                const auto copyHeight =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 44u);
                const auto copyDepth =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 48u);

                if (imageTable == nullptr) {
                    return fail(MissingImageTable, commandIndex, VK_SUCCESS);
                }
                if (imageSlot >= imageTable->slotCount()) {
                    return fail(ImageSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanImageTable::ImageSlot& copySourceSlot = imageTable->slot(imageSlot);
                if (!copySourceSlot.isBound) {
                    return fail(UnboundImportedImage, commandIndex, VK_SUCCESS);
                }
                if (bufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& copyTargetSlot =
                    bufferTable.slot(bufferSlot);
                if (!copyTargetSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if (!isAssignedCommandStreamImageLayout(imageLayoutValue)) {
                    return fail(UnknownImageLayoutValue, commandIndex, VK_SUCCESS);
                }
                if (!isUsableCommandStreamImageAspectMask(aspectMaskValue)) {
                    return fail(UnknownImageAspectMask, commandIndex, VK_SUCCESS);
                }

                const auto& imageDescription = copySourceSlot.description;
                const std::uint32_t mipWidth =
                    std::max(1u, imageDescription.width >> mipLevel);
                const std::uint32_t mipHeight =
                    std::max(1u, imageDescription.height >> mipLevel);
                const std::uint32_t mipDepth =
                    std::max(1u, imageDescription.depth >> mipLevel);
                if (mipLevel >= imageDescription.mipLevelCount || arrayLayerCount == 0u
                    || baseArrayLayer + arrayLayerCount > imageDescription.arrayLayerCount
                    || copyWidth == 0u || copyHeight == 0u || copyDepth == 0u
                    || copyWidth > mipWidth || copyHeight > mipHeight
                    || copyDepth > mipDepth) {
                    return fail(ImageSubresourceOutOfRange, commandIndex, VK_SUCCESS);
                }
                const std::uint64_t copyByteCount =
                    static_cast<std::uint64_t>(commandStreamImageFormatTexelByteSize(
                        static_cast<CommandStreamImageFormat>(imageDescription.formatValue)))
                    * copyWidth * copyHeight * copyDepth * arrayLayerCount;
                if (bufferByteOffset + copyByteCount > copyTargetSlot.byteSize) {
                    return fail(CopyRangeOutOfBounds, commandIndex, VK_SUCCESS);
                }

                VkBufferImageCopy copyRegion{};
                copyRegion.bufferOffset = bufferByteOffset;
                copyRegion.bufferRowLength = 0u;   // tightly packed
                copyRegion.bufferImageHeight = 0u; // tightly packed
                copyRegion.imageSubresource.aspectMask =
                    mapCommandStreamImageAspectMask(aspectMaskValue);
                copyRegion.imageSubresource.mipLevel = mipLevel;
                copyRegion.imageSubresource.baseArrayLayer = baseArrayLayer;
                copyRegion.imageSubresource.layerCount = arrayLayerCount;
                copyRegion.imageExtent = VkExtent3D{copyWidth, copyHeight, copyDepth};
                vkCmdCopyImageToBuffer(
                    commandBuffer, copySourceSlot.image,
                    mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(imageLayoutValue)),
                    copyTargetSlot.buffer, 1u, &copyRegion);
                break;
            }
            case CommandStreamOpcode::BeginRendering: {
                // Pinned payload: +0 renderingTemplateSlot u32, +4 reserved.
                const auto renderingTemplateSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                if (hasOpenRenderingScope) {
                    return fail(NestedRenderingScope, commandIndex, VK_SUCCESS);
                }
                if (renderingTemplateTableView == nullptr) {
                    return fail(MissingRenderingTemplateTable, commandIndex, VK_SUCCESS);
                }
                if (renderingTemplateSlot >= renderingTemplateTableView->templateCount()) {
                    return fail(RenderingTemplateSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const CommandStreamRenderingTemplateRecord templateRecord =
                    renderingTemplateTableView->templateRecord(renderingTemplateSlot);

                // Resolve one attachment record into a VkRenderingAttachmentInfo, minus
                // its clear value (the caller fills color vs depth/stencil clears).
                const auto resolveAttachment =
                    [&](std::uint32_t attachmentIndex, VkRenderingAttachmentInfo& outInfo,
                        CommandStreamRenderingAttachmentRecord& outRecord)
                    -> std::optional<CommandBufferRecordingError> {
                    outRecord = renderingTemplateTableView->attachmentRecord(
                        renderingTemplateSlot, attachmentIndex);
                    if (imageViewTable == nullptr) {
                        return MissingImageViewTable;
                    }
                    if (outRecord.imageViewSlot >= imageViewTable->slotCount()) {
                        return ImageViewSlotOutOfRange;
                    }
                    outInfo = VkRenderingAttachmentInfo{};
                    outInfo.sType = VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO;
                    outInfo.imageView = imageViewTable->imageView(outRecord.imageViewSlot);
                    outInfo.imageLayout = mapCommandStreamImageLayout(
                        static_cast<CommandStreamImageLayout>(outRecord.imageLayoutValue));
                    outInfo.loadOp = mapCommandStreamAttachmentLoadOperation(
                        static_cast<CommandStreamAttachmentLoadOperation>(outRecord.loadOpValue));
                    outInfo.storeOp = mapCommandStreamAttachmentStoreOperation(
                        static_cast<CommandStreamAttachmentStoreOperation>(outRecord.storeOpValue));
                    return std::nullopt;
                };

                std::vector<VkRenderingAttachmentInfo> colorAttachmentInfos;
                colorAttachmentInfos.reserve(templateRecord.colorAttachmentCount);
                for (std::uint32_t colorIndex = 0;
                     colorIndex < templateRecord.colorAttachmentCount; ++colorIndex) {
                    VkRenderingAttachmentInfo colorInfo{};
                    CommandStreamRenderingAttachmentRecord colorRecord{};
                    if (const auto attachmentError =
                            resolveAttachment(colorIndex, colorInfo, colorRecord)) {
                        return fail(*attachmentError, commandIndex, VK_SUCCESS);
                    }
                    std::memcpy(&colorInfo.clearValue.color.float32, colorRecord.clearValue,
                                sizeof colorRecord.clearValue);
                    colorAttachmentInfos.push_back(colorInfo);
                }

                VkRenderingAttachmentInfo depthAttachmentInfo{};
                const bool hasDepthAttachment = templateRecord.depthAttachmentPresent != 0u;
                if (hasDepthAttachment) {
                    CommandStreamRenderingAttachmentRecord depthRecord{};
                    if (const auto attachmentError = resolveAttachment(
                            templateRecord.colorAttachmentCount, depthAttachmentInfo,
                            depthRecord)) {
                        return fail(*attachmentError, commandIndex, VK_SUCCESS);
                    }
                    // Depth clear: clearValue[0] = depth (float), clearValue[1] bits = stencil.
                    depthAttachmentInfo.clearValue.depthStencil.depth = depthRecord.clearValue[0];
                    std::memcpy(&depthAttachmentInfo.clearValue.depthStencil.stencil,
                                &depthRecord.clearValue[1],
                                sizeof depthAttachmentInfo.clearValue.depthStencil.stencil);
                }

                VkRenderingInfo renderingInfo{};
                renderingInfo.sType = VK_STRUCTURE_TYPE_RENDERING_INFO;
                renderingInfo.renderArea.offset =
                    VkOffset2D{templateRecord.renderAreaOffsetX,
                               templateRecord.renderAreaOffsetY};
                renderingInfo.renderArea.extent =
                    VkExtent2D{templateRecord.renderAreaWidth,
                               templateRecord.renderAreaHeight};
                renderingInfo.layerCount = templateRecord.layerCount;
                renderingInfo.viewMask = templateRecord.viewMask;
                renderingInfo.colorAttachmentCount =
                    static_cast<std::uint32_t>(colorAttachmentInfos.size());
                renderingInfo.pColorAttachments = colorAttachmentInfos.data();
                renderingInfo.pDepthAttachment =
                    hasDepthAttachment ? &depthAttachmentInfo : nullptr;
                vkCmdBeginRendering(commandBuffer, &renderingInfo);
                hasOpenRenderingScope = true;
                openRenderingTemplateSlot = renderingTemplateSlot;
                break;
            }
            case CommandStreamOpcode::EndRendering: {
                if (!hasOpenRenderingScope) {
                    return fail(RenderingScopeNotOpen, commandIndex, VK_SUCCESS);
                }
                vkCmdEndRendering(commandBuffer);
                hasOpenRenderingScope = false;
                break;
            }
            case CommandStreamOpcode::BindGraphicsPipeline: {
                // Pinned payload: +0 graphicsPipelineSlot u32, +4 reserved.
                const auto graphicsPipelineSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                if (!hasOpenRenderingScope) {
                    return fail(GraphicsCommandOutsideRenderingScope, commandIndex,
                                VK_SUCCESS);
                }
                if (graphicsPipelineTable == nullptr) {
                    return fail(MissingGraphicsPipelineTable, commandIndex, VK_SUCCESS);
                }
                if (graphicsPipelineSlot >= graphicsPipelineTable->slotCount()) {
                    return fail(GraphicsPipelineSlotOutOfRange, commandIndex, VK_SUCCESS);
                }

                // §9.11 record-time cross-table check: the pipeline's declared
                // attachment formats must match the open scope's template, each
                // template attachment format resolved through its image view. An open
                // scope guarantees imageViewTable was present at BeginRendering.
                const CommandStreamGraphicsPipelineRecord& pipelineRecord =
                    graphicsPipelineTable->pipelineRecord(graphicsPipelineSlot);
                const CommandStreamRenderingTemplateRecord templateRecord =
                    renderingTemplateTableView->templateRecord(openRenderingTemplateSlot);
                if (pipelineRecord.colorAttachmentCount
                    != templateRecord.colorAttachmentCount) {
                    return fail(AttachmentFormatMismatch, commandIndex, VK_SUCCESS);
                }
                const bool pipelineHasDepthAttachment =
                    pipelineRecord.depthAttachmentFormatValue != 0u;
                if (pipelineHasDepthAttachment
                    != (templateRecord.depthAttachmentPresent == 1u)) {
                    return fail(AttachmentFormatMismatch, commandIndex, VK_SUCCESS);
                }
                const std::uint32_t attachmentCount =
                    templateRecord.colorAttachmentCount
                    + templateRecord.depthAttachmentPresent;
                for (std::uint32_t attachmentIndex = 0; attachmentIndex < attachmentCount;
                     ++attachmentIndex) {
                    const CommandStreamRenderingAttachmentRecord attachmentRecord =
                        renderingTemplateTableView->attachmentRecord(
                            openRenderingTemplateSlot, attachmentIndex);
                    const std::uint32_t attachmentFormatValue =
                        imageViewTable->description(attachmentRecord.imageViewSlot)
                            .formatValue;
                    const std::uint32_t pipelineFormatValue =
                        attachmentIndex < templateRecord.colorAttachmentCount
                            ? pipelineRecord.colorAttachmentFormatValues[attachmentIndex]
                            : pipelineRecord.depthAttachmentFormatValue;
                    if (attachmentFormatValue != pipelineFormatValue) {
                        return fail(AttachmentFormatMismatch, commandIndex, VK_SUCCESS);
                    }
                }

                const VulkanGraphicsPipelineTable::GraphicsPipelineSlot& boundGraphicsSlot =
                    graphicsPipelineTable->slot(graphicsPipelineSlot);
                vkCmdBindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
                                  boundGraphicsSlot.pipeline);
                hasBoundGraphicsPipeline = true;
                pushTargetPipelineLayout = boundGraphicsSlot.pipelineLayout;
                pushTargetStageFlags =
                    VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT;
                boundPushConstantByteSize = boundGraphicsSlot.pushConstantByteSize;
                break;
            }
            case CommandStreamOpcode::SetViewport: {
                // Pinned payload: +0 x f32, +4 y f32, +8 width f32, +12 height f32,
                // +16 minDepth f32, +20 maxDepth f32.
                if (!hasOpenRenderingScope) {
                    return fail(GraphicsCommandOutsideRenderingScope, commandIndex,
                                VK_SUCCESS);
                }
                VkViewport viewport{};
                viewport.x = readPayloadValue<float>(commandRecord.payloadBytes, 0u);
                viewport.y = readPayloadValue<float>(commandRecord.payloadBytes, 4u);
                viewport.width = readPayloadValue<float>(commandRecord.payloadBytes, 8u);
                viewport.height = readPayloadValue<float>(commandRecord.payloadBytes, 12u);
                viewport.minDepth = readPayloadValue<float>(commandRecord.payloadBytes, 16u);
                viewport.maxDepth = readPayloadValue<float>(commandRecord.payloadBytes, 20u);
                vkCmdSetViewport(commandBuffer, 0u, 1u, &viewport);
                hasSetViewport = true;
                break;
            }
            case CommandStreamOpcode::SetScissor: {
                // Pinned payload: +0 offsetX i32, +4 offsetY i32, +8 width u32,
                // +12 height u32.
                if (!hasOpenRenderingScope) {
                    return fail(GraphicsCommandOutsideRenderingScope, commandIndex,
                                VK_SUCCESS);
                }
                VkRect2D scissor{};
                scissor.offset.x =
                    readPayloadValue<std::int32_t>(commandRecord.payloadBytes, 0u);
                scissor.offset.y =
                    readPayloadValue<std::int32_t>(commandRecord.payloadBytes, 4u);
                scissor.extent.width =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 8u);
                scissor.extent.height =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 12u);
                vkCmdSetScissor(commandBuffer, 0u, 1u, &scissor);
                hasSetScissor = true;
                break;
            }
            case CommandStreamOpcode::Draw: {
                // Pinned payload: +0 vertexCount u32, +4 instanceCount u32,
                // +8 firstVertex u32, +12 firstInstance u32.
                if (!hasOpenRenderingScope) {
                    return fail(GraphicsCommandOutsideRenderingScope, commandIndex,
                                VK_SUCCESS);
                }
                if (!hasBoundGraphicsPipeline) {
                    return fail(NoBoundGraphicsPipeline, commandIndex, VK_SUCCESS);
                }
                if (!hasSetViewport || !hasSetScissor) {
                    return fail(ViewportOrScissorNotSet, commandIndex, VK_SUCCESS);
                }
                vkCmdDraw(commandBuffer,
                          readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u),
                          readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u),
                          readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 8u),
                          readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 12u));
                break;
            }
            case CommandStreamOpcode::DrawIndirect: {
                // Pinned payload: +0 bufferSlot u32, +4 drawCount u32,
                // +8 bufferOffset u64, +16 strideByteCount u32, +20 reserved.
                const auto bufferSlot =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 0u);
                const auto drawCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 4u);
                const auto bufferOffset =
                    readPayloadValue<std::uint64_t>(commandRecord.payloadBytes, 8u);
                const auto strideByteCount =
                    readPayloadValue<std::uint32_t>(commandRecord.payloadBytes, 16u);
                if (!hasOpenRenderingScope) {
                    return fail(GraphicsCommandOutsideRenderingScope, commandIndex,
                                VK_SUCCESS);
                }
                if (!hasBoundGraphicsPipeline) {
                    return fail(NoBoundGraphicsPipeline, commandIndex, VK_SUCCESS);
                }
                if (!hasSetViewport || !hasSetScissor) {
                    return fail(ViewportOrScissorNotSet, commandIndex, VK_SUCCESS);
                }
                if (drawCount != 1u) {
                    return fail(UnsupportedIndirectDrawCount, commandIndex, VK_SUCCESS);
                }
                if (strideByteCount != sizeof(VkDrawIndirectCommand)) {
                    return fail(InvalidIndirectDrawStride, commandIndex, VK_SUCCESS);
                }
                if (bufferSlot >= bufferTable.slotCount()) {
                    return fail(BufferSlotOutOfRange, commandIndex, VK_SUCCESS);
                }
                const VulkanBufferTable::BufferSlot& drawArgumentsSlot =
                    bufferTable.slot(bufferSlot);
                if (!drawArgumentsSlot.isBound) {
                    return fail(UnboundImportedBuffer, commandIndex, VK_SUCCESS);
                }
                if ((drawArgumentsSlot.neutralUsageFlags
                     & static_cast<std::uint32_t>(CommandStreamBufferUsage::Indirect))
                    == 0u) {
                    return fail(MissingIndirectUsage, commandIndex, VK_SUCCESS);
                }
                if (bufferOffset % 4u != 0u) {
                    return fail(MisalignedIndirectOffset, commandIndex, VK_SUCCESS);
                }
                if (bufferOffset + static_cast<std::uint64_t>(drawCount)
                        * sizeof(VkDrawIndirectCommand)
                    > drawArgumentsSlot.byteSize) {
                    return fail(IndirectArgumentsOutOfBounds, commandIndex, VK_SUCCESS);
                }
                // The GPU decides the workload at execution time; the CPU prerecorded
                // everything (the GPU-driven shape of ADR-0001).
                vkCmdDrawIndirect(commandBuffer, drawArgumentsSlot.buffer, bufferOffset,
                                  drawCount, strideByteCount);
                break;
            }
            default:
                return fail(UnsupportedOpcode, commandIndex, VK_SUCCESS);
        }
        ++commandIndex;
    }

    vulkanResult = vkEndCommandBuffer(commandBuffer);
    if (vulkanResult != VK_SUCCESS) {
        return fail(CommandBufferEndFailed, noCommandIndex, vulkanResult);
    }
    return {};
}

} // namespace BarriEww
