#pragma once

#include "BarriEww/Rendering/Foundation/ExecutionIdentity.hpp"
#include "BarriEww/Rendering/Foundation/RenderingErrorCode.hpp"
#include "BarriEww/Rendering/Foundation/ResourceHandle.hpp"

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace BarriEww::Rendering::Foundation {

/**
 * @note ThreadSafety: Immutable value; safe to publish through the completion queue.
 * Structured failure description used inside Native boundaries. It never holds a Java Throwable
 * and it stores bounded text so diagnostics cannot allocate unbounded memory.
 */
struct RenderingFailure {
    static constexpr std::size_t m_operation_name_capacity = 64u;
    static constexpr std::size_t m_detail_capacity = 192u;

    RenderingErrorCode m_error_code = RenderingErrorCode::INTERNAL_FAILURE;
    std::optional<ExecutionIdentity> m_execution_identity;
    std::uint32_t m_pass_identifier = 0u;
    std::optional<ResourceHandle> m_resource_handle;
    std::array<char, m_operation_name_capacity> m_operation_name{};
    std::array<char, m_detail_capacity> m_detail{};

    /**
     * @param RenderingErrorCode errorCode Failure category
     * @param std::optional<ExecutionIdentity> executionIdentity Execution that failed
     * @param std::uint32_t passIdentifier Pass that failed; zero means no specific pass
     * @param std::optional<ResourceHandle> resourceHandle Resource involved, if any
     * @param std::string_view operationName Failed-operation name; truncated to capacity
     * @param std::string_view detail Additional diagnostic text; truncated to capacity
     * @return RenderingFailure Populated failure value
     */
    [[nodiscard]] static RenderingFailure create(
        RenderingErrorCode errorCode,
        std::optional<ExecutionIdentity> executionIdentity,
        std::uint32_t passIdentifier,
        std::optional<ResourceHandle> resourceHandle,
        std::string_view operationName,
        std::string_view detail) noexcept {
        RenderingFailure failure;
        failure.m_error_code = errorCode;
        failure.m_execution_identity = executionIdentity;
        failure.m_pass_identifier = passIdentifier;
        failure.m_resource_handle = resourceHandle;
        copyBounded(operationName, failure.m_operation_name);
        copyBounded(detail, failure.m_detail);
        return failure;
    }

    /**
     * @return std::string_view Stored operation name without its padding
     */
    [[nodiscard]] std::string_view operationName() const noexcept {
        return viewOf(m_operation_name);
    }

    /**
     * @return std::string_view Stored diagnostic detail without its padding
     */
    [[nodiscard]] std::string_view detail() const noexcept {
        return viewOf(m_detail);
    }

    /**
     * @return std::string Bounded single-line diagnostic including the identity chain
     */
    [[nodiscard]] std::string formatDiagnostic() const {
        std::string diagnostic;
        diagnostic.reserve(256u);
        diagnostic.append(std::to_string(renderingErrorProtocolCode(m_error_code)));
        diagnostic.append(" in ").append(operationName());
        if (m_execution_identity.has_value()) {
            diagnostic.append(" [graph=")
                .append(std::to_string(m_execution_identity->m_graph_identifier))
                .append(", sequence=")
                .append(std::to_string(m_execution_identity->m_execution_sequence))
                .push_back(']');
        }
        if (m_pass_identifier != 0u) {
            diagnostic.append(" pass=").append(std::to_string(m_pass_identifier));
        }
        if (m_resource_handle.has_value()) {
            diagnostic.append(" resource=")
                .append(std::to_string(m_resource_handle->m_slot_index));
        }
        if (!detail().empty()) {
            diagnostic.append(": ").append(detail());
        }
        return diagnostic;
    }

private:
    static void copyBounded(std::string_view sourceText,
                            std::array<char, m_operation_name_capacity>& destination) noexcept {
        const std::size_t copiedCount = sourceText.size() < destination.size() - 1u
            ? sourceText.size() : destination.size() - 1u;
        for (std::size_t index = 0u; index < copiedCount; ++index) {
            destination[index] = sourceText[index];
        }
        destination[copiedCount] = '\0';
    }

    static void copyBounded(std::string_view sourceText,
                            std::array<char, m_detail_capacity>& destination) noexcept {
        const std::size_t copiedCount = sourceText.size() < destination.size() - 1u
            ? sourceText.size() : destination.size() - 1u;
        for (std::size_t index = 0u; index < copiedCount; ++index) {
            destination[index] = sourceText[index];
        }
        destination[copiedCount] = '\0';
    }

    template <std::size_t Capacity>
    [[nodiscard]] static std::string_view viewOf(
        const std::array<char, Capacity>& text) noexcept {
        std::size_t length = 0u;
        while (length < Capacity && text[length] != '\0') {
            ++length;
        }
        return std::string_view(text.data(), length);
    }
};

} // namespace BarriEww::Rendering::Foundation
