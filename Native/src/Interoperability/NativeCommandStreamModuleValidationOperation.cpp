#include "NativeCommandStreamModuleValidationOperation.hpp"

#include <cstddef>
#include <cstdint>
#include <limits>
#include <span>

namespace BarriEww::interoperability {

NativeCommandStreamModuleValidationOperationResult
executeNativeCommandStreamModuleValidationVersion1(
    const void* moduleBytes,
    std::uint64_t moduleByteSize,
    NativeCommandStreamModuleValidationStatus* validationStatus,
    NativeCommandStreamModuleValidationFunction validationFunction) noexcept {
    if (validationStatus == nullptr) {
        return NativeCommandStreamModuleValidationOperationResult::InvalidArgument;
    }
    *validationStatus = {};

    if (moduleBytes == nullptr || validationFunction == nullptr
        || moduleByteSize > std::numeric_limits<std::size_t>::max()) {
        return NativeCommandStreamModuleValidationOperationResult::InvalidArgument;
    }

    try {
        const auto moduleByteSpan = std::span{
            static_cast<const std::byte*>(moduleBytes),
            static_cast<std::size_t>(moduleByteSize)};
        const auto validationResult = validationFunction(moduleByteSpan);
        if (validationResult.has_value()) {
            return NativeCommandStreamModuleValidationOperationResult::Success;
        }

        const CommandStreamModuleValidationFailure& validationFailure =
            validationResult.error();
        validationStatus->m_moduleValidationErrorCode =
            static_cast<std::uint32_t>(validationFailure.m_error);
        validationStatus->m_moduleByteOffset = validationFailure.m_byteOffset;
        if (validationFailure.m_laneStreamFailure.has_value()) {
            validationStatus->m_laneStreamValidationErrorCode =
                static_cast<std::uint32_t>(validationFailure.m_laneStreamFailure->m_error);
            validationStatus->m_laneStreamByteOffset =
                validationFailure.m_laneStreamFailure->m_byteOffset;
        }
        return NativeCommandStreamModuleValidationOperationResult::ValidationFailure;
    } catch (...) {
        *validationStatus = {};
        return NativeCommandStreamModuleValidationOperationResult::InternalFailure;
    }
}

} // namespace BarriEww::interoperability
