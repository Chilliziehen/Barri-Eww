#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <vector>

#include "BarriEww/CommandStream/CommandStreamBarrierBatchTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamBufferBarrierRecord.hpp"
#include "BarriEww/CommandStream/CommandStreamBufferHandleTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamBufferMemoryKind.hpp"
#include "BarriEww/CommandStream/CommandStreamBufferUsage.hpp"
#include "BarriEww/CommandStream/CommandStreamImageViewHandleTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamModuleSectionType.hpp"
#include "BarriEww/CommandStream/CommandStreamModuleValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamGraphicsPipelineTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamImageHandleTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamOpcode.hpp"
#include "BarriEww/CommandStream/CommandStreamRenderingTemplateTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamShaderModuleTableValidator.hpp"
#include "BarriEww/CommandStream/CommandStreamValidator.hpp"

using BarriEww::CommandStreamBarrierBatchTableValidator;
using BarriEww::CommandStreamGraphicsPipelineTableValidator;
using BarriEww::CommandStreamRenderingTemplateTableValidator;
using BarriEww::CommandStreamBufferHandleTableValidator;
using BarriEww::CommandStreamBufferMemoryKind;
using BarriEww::CommandStreamBufferUsage;
using BarriEww::CommandStreamImageHandleTableValidator;
using BarriEww::CommandStreamImageViewHandleTableValidator;
using BarriEww::CommandStreamShaderModuleTableValidator;
using BarriEww::CommandStreamModuleSectionType;
using BarriEww::CommandStreamModuleValidator;
using BarriEww::CommandStreamOpcode;
using BarriEww::CommandStreamValidator;

namespace {

/** Reads a whole binary file from the shared repository fixture directory. */
std::vector<std::byte> readTestDataFile(const char* relativeFilePath) {
    const std::string absoluteFilePath =
        std::string(BARRIEWW_TEST_DATA_DIRECTORY) + "/" + relativeFilePath;
    std::ifstream fileStream(absoluteFilePath, std::ios::binary | std::ios::ate);
    REQUIRE(fileStream.is_open());
    const std::streamsize fileByteCount = fileStream.tellg();
    fileStream.seekg(0);
    std::vector<std::byte> fileBytes(static_cast<std::size_t>(fileByteCount));
    fileStream.read(reinterpret_cast<char*>(fileBytes.data()), fileByteCount);
    return fileBytes;
}

/** Reads one little-endian u32 out of a payload span. */
std::uint32_t readUnsignedInteger(std::span<const std::byte> payloadBytes,
                                  std::size_t byteOffset) {
    std::uint32_t value = 0;
    std::memcpy(&value, payloadBytes.data() + byteOffset, sizeof value);
    return value;
}

} // namespace

// Cross-language arbiter (ADR-0002): the same committed golden file must be produced
// byte-exactly by the Java CommandStreamWriter (Core test) and accepted + decoded
// correctly by this C++ validator. A disagreement here means the ABI drifted.
TEST_CASE("Committed golden lane stream validates and decodes as authored",
          "[commandStream][golden]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/TwoCommandLaneStream.becs");
    REQUIRE(goldenBytes.size() == 80u);

    const auto validationResult = CommandStreamValidator::validate(goldenBytes);
    REQUIRE(validationResult.has_value());
    REQUIRE(validationResult->laneIndex() == 0u);
    REQUIRE(validationResult->commandCount() == 2u);
    REQUIRE(validationResult->graphHash() == 0x0102030405060708ull);

    auto commandIterator = validationResult->begin();
    const auto drawRecord = *commandIterator;
    REQUIRE(drawRecord.m_opcode == CommandStreamOpcode::Draw);
    REQUIRE(drawRecord.m_payloadBytes.size() == 16u);
    REQUIRE(readUnsignedInteger(drawRecord.m_payloadBytes, 0u) == 3u);  // vertexCount
    REQUIRE(readUnsignedInteger(drawRecord.m_payloadBytes, 4u) == 1u);  // instanceCount
    REQUIRE(readUnsignedInteger(drawRecord.m_payloadBytes, 8u) == 0u);  // firstVertex
    REQUIRE(readUnsignedInteger(drawRecord.m_payloadBytes, 12u) == 0u); // firstInstance

    ++commandIterator;
    const auto dispatchRecord = *commandIterator;
    REQUIRE(dispatchRecord.m_opcode == CommandStreamOpcode::Dispatch);
    REQUIRE(readUnsignedInteger(dispatchRecord.m_payloadBytes, 0u) == 1u); // groupCountX
    REQUIRE(readUnsignedInteger(dispatchRecord.m_payloadBytes, 4u) == 2u); // groupCountY
    REQUIRE(readUnsignedInteger(dispatchRecord.m_payloadBytes, 8u) == 3u); // groupCountZ

    ++commandIterator;
    REQUIRE(commandIterator == validationResult->end());
}

// ImageViewHandleTable ABI arbiter: Java emits the committed table byte-exactly, and this
// Native test validates and decodes the same fixture. The source slots are deliberately
// not resolved here; that is VulkanImageViewTable's cross-table responsibility.
TEST_CASE("Committed ImageView table golden validates and decodes as authored",
          "[commandStream][golden][imageViewHandleTable]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/ImageViewHandleTable.becs");
    REQUIRE(goldenBytes.size() == 72u);

    const auto validationResult =
        CommandStreamImageViewHandleTableValidator::validate(goldenBytes);
    REQUIRE(validationResult.has_value());
    REQUIRE(validationResult->entryCount() == 2u);

    const auto firstEntry = validationResult->entry(0u);
    REQUIRE(firstEntry.m_imageSlot == 4u);
    REQUIRE(firstEntry.m_imageViewKindValue == 2u);
    REQUIRE(firstEntry.m_formatValue == 1u);
    REQUIRE(firstEntry.m_aspectMaskValue == 0x1u);
    REQUIRE(firstEntry.m_baseMipLevel == 1u);
    REQUIRE(firstEntry.m_mipLevelCount == 2u);
    REQUIRE(firstEntry.m_baseArrayLayer == 3u);
    REQUIRE(firstEntry.m_arrayLayerCount == 1u);

    const auto secondEntry = validationResult->entry(1u);
    REQUIRE(secondEntry.m_imageSlot == 8u);
    REQUIRE(secondEntry.m_imageViewKindValue == 3u);
    REQUIRE(secondEntry.m_formatValue == 5u);
    REQUIRE(secondEntry.m_aspectMaskValue == 0x2u);
    REQUIRE(secondEntry.m_baseMipLevel == 0u);
    REQUIRE(secondEntry.m_mipLevelCount == 1u);
    REQUIRE(secondEntry.m_baseArrayLayer == 0u);
    REQUIRE(secondEntry.m_arrayLayerCount == 1u);
}

// RenderingTemplateTable ABI arbiter: Java emits the committed table byte-exactly, and
// this Native test validates and decodes the same fixture. The source image-view slot is
// deliberately not resolved here; that is the recorder's cross-table responsibility.
TEST_CASE("Committed rendering template table golden validates and decodes as authored",
          "[commandStream][golden][renderingTemplateTable]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/RenderingTemplateTable.becs");
    REQUIRE(goldenBytes.size() == 80u);

    const auto validationResult =
        CommandStreamRenderingTemplateTableValidator::validate(goldenBytes);
    REQUIRE(validationResult.has_value());
    REQUIRE(validationResult->templateCount() == 1u);

    const auto record = validationResult->templateRecord(0u);
    REQUIRE(record.m_colorAttachmentCount == 1u);
    REQUIRE(record.m_depthAttachmentPresent == 0u);
    REQUIRE(record.m_renderAreaWidth == 8u);
    REQUIRE(record.m_renderAreaHeight == 8u);
    REQUIRE(record.m_layerCount == 1u);

    const auto attachment = validationResult->attachmentRecord(0u, 0u);
    REQUIRE(attachment.m_imageViewSlot == 0u);
    REQUIRE(attachment.m_imageLayoutValue == 2u); // ColorAttachment
    REQUIRE(attachment.m_loadOpValue == 1u);      // Clear
    REQUIRE(attachment.m_storeOpValue == 0u);     // Store
    REQUIRE(attachment.m_clearValue[3] == 1.0f);
}

// GraphicsPipelineTable ABI arbiter: Java emits the committed table byte-exactly, and
// this Native test validates and decodes the same fixture. Shader-module slots are
// deliberately not resolved here; that is the materialization's cross-table check.
TEST_CASE("Committed graphics pipeline table golden validates and decodes as authored",
          "[commandStream][golden][graphicsPipelineTable]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/GraphicsPipelineTable.becs");
    REQUIRE(goldenBytes.size() == 88u);

    const auto validationResult =
        CommandStreamGraphicsPipelineTableValidator::validate(goldenBytes);
    REQUIRE(validationResult.has_value());
    REQUIRE(validationResult->pipelineCount() == 1u);

    const auto record = validationResult->pipelineRecord(0u);
    REQUIRE(record.m_vertexShaderModuleSlot == 0u);
    REQUIRE(record.m_fragmentShaderModuleSlot == 1u);
    REQUIRE(record.m_pushConstantByteSize == 8u);
    REQUIRE(record.m_topologyValue == 4u); // TriangleList
    REQUIRE(record.m_colorAttachmentCount == 1u);
    REQUIRE(record.m_colorAttachmentFormatValues[0] == 1u); // R8G8B8A8Unorm
    REQUIRE(record.m_colorAttachmentFormatValues[7] == 0u);
    REQUIRE(record.m_depthAttachmentFormatValue == 5u); // D32Float
    REQUIRE(record.m_depthTestEnable == 1u);
    REQUIRE(record.m_depthWriteEnable == 1u);
    REQUIRE(record.m_depthCompareOperationValue == 4u); // LessOrEqual
    REQUIRE(record.m_cullModeValue == 3u);              // Back
    REQUIRE(record.m_frontFaceValue == 1u);             // CounterClockwise
}

// Module-level arbiter: the same committed golden module must be produced byte-exactly
// by the Java CommandStreamModuleWriter (Core test) and accepted + decoded correctly
// here. Layout: schema-valid BufferHandleTable (staging + device + imported) +
// lane 0 (Draw+Dispatch) + lane 1 (single Draw), shared graphHash.
TEST_CASE("Committed golden module validates and decodes as authored",
          "[commandStream][golden]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/BufferTableAndTwoLaneModule.becs");
    REQUIRE(goldenBytes.size() == 488u);

    const auto validationResult = CommandStreamModuleValidator::validate(goldenBytes);
    REQUIRE(validationResult.has_value());
    REQUIRE(validationResult->graphHash() == 0x0102030405060708ull);
    REQUIRE(validationResult->laneStreamCount() == 2u);
    REQUIRE(validationResult->sectionEntries().size() == 4u);

    const auto barrierTableSection =
        validationResult->findSection(CommandStreamModuleSectionType::BarrierBatchTable);
    REQUIRE(barrierTableSection.has_value());
    const auto barrierTableValidationResult =
        CommandStreamBarrierBatchTableValidator::validate(*barrierTableSection);
    REQUIRE(barrierTableValidationResult.has_value());
    REQUIRE(barrierTableValidationResult->batchCount() == 2u);
    const auto goldenGlobalBarrier = barrierTableValidationResult->globalBarrier(0u, 0u);
    REQUIRE(goldenGlobalBarrier.m_sourceAccessMask == 0x1000u);   // TRANSFER_WRITE
    REQUIRE(goldenGlobalBarrier.m_destinationAccessMask == 0x800u); // TRANSFER_READ
    const auto goldenBufferBarrier = barrierTableValidationResult->bufferBarrier(1u, 0u);
    REQUIRE(goldenBufferBarrier.m_bufferSlot == 1u);
    REQUIRE(goldenBufferBarrier.m_byteCount
            == BarriEww::CommandStreamBufferBarrierRecord::m_wholeByteCount);

    const auto bufferTableSection =
        validationResult->findSection(CommandStreamModuleSectionType::BufferHandleTable);
    REQUIRE(bufferTableSection.has_value());
    const auto tableValidationResult =
        CommandStreamBufferHandleTableValidator::validate(*bufferTableSection);
    REQUIRE(tableValidationResult.has_value());
    REQUIRE(tableValidationResult->entryCount() == 3u);

    const auto stagingEntry = tableValidationResult->entry(0u);
    REQUIRE(stagingEntry.m_byteSize == 64u);
    REQUIRE(stagingEntry.m_usageFlags
            == static_cast<std::uint32_t>(CommandStreamBufferUsage::TransferSource));
    REQUIRE(stagingEntry.m_memoryKindValue
            == static_cast<std::uint32_t>(
                   CommandStreamBufferMemoryKind::HostVisiblePersistentMapped));
    const auto deviceEntry = tableValidationResult->entry(1u);
    REQUIRE(deviceEntry.m_byteSize == 64u);
    REQUIRE(deviceEntry.m_usageFlags
            == static_cast<std::uint32_t>(CommandStreamBufferUsage::TransferDestination));
    REQUIRE(deviceEntry.m_memoryKindValue
            == static_cast<std::uint32_t>(CommandStreamBufferMemoryKind::DeviceLocal));
    const auto importedEntry = tableValidationResult->entry(2u);
    REQUIRE(importedEntry.isImported());
    REQUIRE(importedEntry.m_importIdentifier == 1001u);

    const auto& laneZeroView = validationResult->laneStream(0u);
    REQUIRE(laneZeroView.commandCount() == 2u);
    auto laneZeroIterator = laneZeroView.begin();
    REQUIRE((*laneZeroIterator).m_opcode == CommandStreamOpcode::Draw);
    REQUIRE(readUnsignedInteger((*laneZeroIterator).m_payloadBytes, 0u) == 3u);
    ++laneZeroIterator;
    REQUIRE((*laneZeroIterator).m_opcode == CommandStreamOpcode::Dispatch);
    REQUIRE(readUnsignedInteger((*laneZeroIterator).m_payloadBytes, 8u) == 3u); // groupCountZ

    const auto& laneOneView = validationResult->laneStream(1u);
    REQUIRE(laneOneView.commandCount() == 1u);
    const auto laneOneDrawRecord = *laneOneView.begin();
    REQUIRE(laneOneDrawRecord.m_opcode == CommandStreamOpcode::Draw);
    REQUIRE(readUnsignedInteger(laneOneDrawRecord.m_payloadBytes, 0u) == 6u); // vertexCount
}

// Full-frame module arbiter (structure side): the committed FirstTriangleModule must
// be produced byte-exactly by the Java write-side composition (Core test) and must
// validate and decode here — module container, every table section and the lane-0
// stream. GPU replay of the same fixture lives in GraphicsModuleExecutionTests.
TEST_CASE("Committed first triangle module golden validates and decodes as authored",
          "[commandStream][golden][graphicsModule]") {
    const std::vector<std::byte> goldenBytes =
        readTestDataFile("CommandStream/FirstTriangleModule.becs");
    REQUIRE(goldenBytes.size() == 2280u);

    const auto moduleView = CommandStreamModuleValidator::validate(goldenBytes);
    REQUIRE(moduleView.has_value());
    REQUIRE(moduleView->graphHash() == 0x1122334455667788ull);
    REQUIRE(moduleView->laneStreamCount() == 1u);
    REQUIRE(moduleView->sectionEntries().size() == 8u);

    const auto bufferSection =
        moduleView->findSection(CommandStreamModuleSectionType::BufferHandleTable);
    const auto imageSection =
        moduleView->findSection(CommandStreamModuleSectionType::ImageHandleTable);
    const auto imageViewSection =
        moduleView->findSection(CommandStreamModuleSectionType::ImageViewHandleTable);
    const auto shaderSection =
        moduleView->findSection(CommandStreamModuleSectionType::ShaderModuleTable);
    const auto graphicsPipelineSection =
        moduleView->findSection(CommandStreamModuleSectionType::GraphicsPipelineTable);
    const auto barrierSection =
        moduleView->findSection(CommandStreamModuleSectionType::BarrierBatchTable);
    const auto renderingTemplateSection =
        moduleView->findSection(CommandStreamModuleSectionType::RenderingTemplateTable);
    REQUIRE(bufferSection.has_value());
    REQUIRE(imageSection.has_value());
    REQUIRE(imageViewSection.has_value());
    REQUIRE(shaderSection.has_value());
    REQUIRE(graphicsPipelineSection.has_value());
    REQUIRE(barrierSection.has_value());
    REQUIRE(renderingTemplateSection.has_value());

    // Every table section independently passes its own schema validator.
    REQUIRE(CommandStreamBufferHandleTableValidator::validate(*bufferSection).has_value());
    REQUIRE(CommandStreamImageHandleTableValidator::validate(*imageSection).has_value());
    REQUIRE(CommandStreamImageViewHandleTableValidator::validate(*imageViewSection)
                .has_value());
    REQUIRE(CommandStreamShaderModuleTableValidator::validate(*shaderSection).has_value());
    REQUIRE(CommandStreamBarrierBatchTableValidator::validate(*barrierSection).has_value());
    REQUIRE(CommandStreamRenderingTemplateTableValidator::validate(*renderingTemplateSection)
                .has_value());
    const auto graphicsPipelineTableView =
        CommandStreamGraphicsPipelineTableValidator::validate(*graphicsPipelineSection);
    REQUIRE(graphicsPipelineTableView.has_value());
    const auto pipelineRecord = graphicsPipelineTableView->pipelineRecord(0u);
    REQUIRE(pipelineRecord.m_pushConstantByteSize == 8u);
    REQUIRE(pipelineRecord.m_topologyValue == 4u); // TriangleList
    REQUIRE(pipelineRecord.m_colorAttachmentFormatValues[0] == 1u); // R8G8B8A8Unorm

    // The lane-0 stream decodes as the exact first-triangle command sequence.
    const auto& laneView = moduleView->laneStream(0u);
    REQUIRE(laneView.commandCount() == 10u);
    constexpr CommandStreamOpcode expectedOpcodes[] = {
        CommandStreamOpcode::ExecuteBarrierBatch, CommandStreamOpcode::BeginRendering,
        CommandStreamOpcode::BindGraphicsPipeline,
        CommandStreamOpcode::PushBufferDeviceAddress, CommandStreamOpcode::SetViewport,
        CommandStreamOpcode::SetScissor, CommandStreamOpcode::Draw,
        CommandStreamOpcode::EndRendering, CommandStreamOpcode::ExecuteBarrierBatch,
        CommandStreamOpcode::CopyImageToBuffer};
    std::size_t expectedOpcodeIndex = 0;
    for (const auto commandRecord : laneView) {
        REQUIRE(commandRecord.m_opcode == expectedOpcodes[expectedOpcodeIndex]);
        ++expectedOpcodeIndex;
    }
    REQUIRE(expectedOpcodeIndex == 10u);
}
