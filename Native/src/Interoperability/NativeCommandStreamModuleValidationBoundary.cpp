#include "BarriEww/Interoperability/NativeCommandStreamModuleValidationBoundary.hpp"

#include "BarriEww/CommandStream/CommandStreamModuleValidator.hpp"
#include "NativeCommandStreamModuleValidationOperation.hpp"

extern "C" BarriEww::NativeCommandStreamModuleValidationOperationResult
barriEwwValidateCommandStreamModuleVersion1(
    const void* moduleBytes,
    std::uint64_t moduleByteSize,
    BarriEww::NativeCommandStreamModuleValidationStatus* validationStatus) noexcept {
    return BarriEww::interoperability::executeNativeCommandStreamModuleValidationVersion1(
        moduleBytes, moduleByteSize, validationStatus,
        &BarriEww::CommandStreamModuleValidator::validate);
}
