#include "BarriEww/Vulkan/VulkanUploadRecorder.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <expected>
#include <span>
#include <string_view>
#include <vector>

using namespace BarriEww;
using namespace BarriEww::Rendering::Interoperability;

namespace {

class FakeUploadBackend final : public VulkanUploadBackend {
public:
    std::expected<VulkanStagingAllocation, std::string_view> createStaging(
        std::uint64_t byteSize) override {
        if (m_fail_staging) {
            return std::unexpected("fake staging failure");
        }
        VulkanStagingAllocation staging;
        staging.m_buffer = reinterpret_cast<VkBuffer>(
            static_cast<std::uintptr_t>(100u + m_create_count));
        staging.m_memory = reinterpret_cast<VkDeviceMemory>(
            static_cast<std::uintptr_t>(200u + m_create_count));
        m_staging_bytes.assign(static_cast<std::size_t>(byteSize), std::byte{0});
        staging.m_mapped = m_staging_bytes.data();
        staging.m_byte_size = byteSize;
        ++m_create_count;
        return staging;
    }

    void writeStaging(const VulkanStagingAllocation& staging, std::uint64_t byteOffset,
                      const void* sourceBytes, std::uint64_t byteCount) noexcept override {
        (void) staging;
        ++m_write_count;
        m_last_write_offset = byteOffset;
        m_last_write_byte_count = byteCount;
        if (staging.m_mapped == nullptr) {
            return;
        }
        std::memcpy(static_cast<std::byte*>(staging.m_mapped) + byteOffset, sourceBytes,
                    static_cast<std::size_t>(byteCount));
    }

    void destroyStaging(const VulkanStagingAllocation& staging) noexcept override {
        (void) staging;
        ++m_destroy_count;
    }

    void cmdStagingBarrier(VkCommandBuffer commandBuffer, VkBuffer stagingBuffer) noexcept override {
        (void) commandBuffer;
        (void) stagingBuffer;
        ++m_staging_barrier_count;
    }

    void cmdCopyBuffer(VkCommandBuffer commandBuffer, VkBuffer source, VkBuffer destination,
                       std::uint64_t sourceOffset, std::uint64_t destinationOffset,
                       std::uint64_t byteCount) noexcept override {
        (void) commandBuffer;
        (void) source;
        m_last_destination_buffer = destination;
        m_last_source_offset = sourceOffset;
        m_last_destination_offset = destinationOffset;
        m_last_copy_byte_count = byteCount;
        ++m_copy_buffer_count;
    }

    void cmdCopyBufferToImage(VkCommandBuffer commandBuffer, VkBuffer source,
                              VkImage destination, std::uint64_t sourceOffset,
                              std::uint32_t rowPitchBytes, std::uint32_t texelByteSize,
                              std::uint32_t imageHeight,
                              std::uint32_t width, std::uint32_t height,
                              std::uint32_t mipLevel, std::uint32_t arrayLayer) noexcept override {
        (void) commandBuffer;
        (void) source;
        m_last_destination_image = destination;
        m_last_source_offset = sourceOffset;
        m_last_row_pitch = rowPitchBytes;
        m_last_texel_byte_size = texelByteSize;
        m_last_image_height = imageHeight;
        m_last_copy_width = width;
        m_last_copy_height = height;
        m_last_mip_level = mipLevel;
        m_last_array_layer = arrayLayer;
        ++m_copy_image_count;
    }

    void cmdImageBarrier(VkCommandBuffer commandBuffer, VkImage image,
                         VkImageLayout oldLayout, VkImageLayout newLayout,
                         std::uint32_t aspectMask, std::uint32_t mipLevel,
                         std::uint32_t layerCount) noexcept override {
        (void) commandBuffer;
        (void) image;
        (void) aspectMask;
        (void) mipLevel;
        (void) layerCount;
        m_barrier_layouts.emplace_back(oldLayout, newLayout);
        ++m_image_barrier_count;
    }

    bool m_fail_staging = false;
    std::uint32_t m_create_count = 0u;
    std::uint32_t m_write_count = 0u;
    std::uint32_t m_destroy_count = 0u;
    std::uint32_t m_staging_barrier_count = 0u;
    std::uint32_t m_copy_buffer_count = 0u;
    std::uint32_t m_copy_image_count = 0u;
    std::uint32_t m_image_barrier_count = 0u;
    std::uint64_t m_last_write_offset = 0u;
    std::uint64_t m_last_write_byte_count = 0u;
    VkBuffer m_last_destination_buffer = VK_NULL_HANDLE;
    VkImage m_last_destination_image = VK_NULL_HANDLE;
    std::uint64_t m_last_source_offset = 0u;
    std::uint64_t m_last_destination_offset = 0u;
    std::uint64_t m_last_copy_byte_count = 0u;
    std::uint32_t m_last_row_pitch = 0u;
    std::uint32_t m_last_texel_byte_size = 0u;
    std::uint32_t m_last_image_height = 0u;
    std::uint32_t m_last_copy_width = 0u;
    std::uint32_t m_last_copy_height = 0u;
    std::uint32_t m_last_mip_level = 0u;
    std::uint32_t m_last_array_layer = 0u;
    std::vector<std::pair<VkImageLayout, VkImageLayout>> m_barrier_layouts;
    std::vector<std::byte> m_staging_bytes;
};

class FakeBackingAccess final : public VulkanBackingAccess {
public:
    std::optional<VulkanBufferHandles> getBuffer(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != m_buffer_backing_identifier) {
            return std::nullopt;
        }
        VulkanBufferHandles handles;
        handles.m_buffer = reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(77u));
        handles.m_memory = reinterpret_cast<VkDeviceMemory>(static_cast<std::uintptr_t>(78u));
        handles.m_byte_size = 4096u;
        return handles;
    }

    std::optional<VulkanImageHandles> getImage(
        std::uint64_t backingIdentifier) const noexcept override {
        if (backingIdentifier != m_image_backing_identifier) {
            return std::nullopt;
        }
        VulkanImageHandles handles;
        handles.m_image = reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(88u));
        handles.m_memory = reinterpret_cast<VkDeviceMemory>(static_cast<std::uintptr_t>(89u));
        return handles;
    }

    std::uint64_t m_buffer_backing_identifier = 1u;
    std::uint64_t m_image_backing_identifier = 2u;
};

Rendering::Foundation::ResourceHandle makeBufferHandle() {
    return Rendering::Foundation::ResourceHandle{5u, 1u, 4u, Rendering::Foundation::ResourceKind::BUFFER};
}

Rendering::Foundation::ResourceHandle makeImageHandle() {
    return Rendering::Foundation::ResourceHandle{5u, 3u, 9u, Rendering::Foundation::ResourceKind::IMAGE};
}

FrameResourceEntry makeEntry(const Rendering::Foundation::ResourceHandle& handle,
                             std::uint64_t backingIdentifier) {
    FrameResourceEntry entry;
    entry.m_resource_handle = handle;
    entry.m_backing_identifier = backingIdentifier;
    entry.m_backing_generation = 1u;
    entry.m_table_entry_identifier = 1u;
    return entry;
}

UploadCopyOperation makeBufferOperation() {
    UploadCopyOperation operation;
    operation.m_upload_identifier = 1u;
    operation.m_target_handle = makeBufferHandle();
    operation.m_target_range = Rendering::Foundation::ResourceRange{
        Rendering::Foundation::ResourceRangeKind::BUFFER_BYTES, 0u, 0u, 0u, 0u, 0u, 16u, 16u};
    operation.m_kind = Rendering::Resources::ResourceUploadKind::HOST_WRITE;
    operation.m_blob_relative_offset = 4u;
    operation.m_byte_count = 16u;
    operation.m_declared_pass_identifier = 7u;
    return operation;
}

UploadCopyOperation makeImageOperation() {
    UploadCopyOperation operation;
    operation.m_upload_identifier = 2u;
    operation.m_target_handle = makeImageHandle();
    operation.m_target_range = Rendering::Foundation::ResourceRange{
        Rendering::Foundation::ResourceRangeKind::IMAGE_SUBRESOURCES, 1u, 0u, 1u, 0u, 1u, 0u, 0u};
    operation.m_kind = Rendering::Resources::ResourceUploadKind::BUFFER_IMAGE_COPY;
    operation.m_blob_relative_offset = 0u;
    operation.m_byte_count = 320u * 4u * 240u;
    operation.m_row_pitch_bytes = 320u * 4u;
    operation.m_image_pitch_bytes = 320u * 4u * 240u;
    operation.m_image_width = 320u;
    operation.m_image_height = 240u;
    operation.m_texel_byte_size = 4u;
    return operation;
}

} // namespace

TEST_CASE("Upload recorder copies buffer bytes from staging with the declared offset") {
    FakeUploadBackend backend;
    FakeBackingAccess backingAccess;
    VulkanUploadRecorder recorder(backend, backingAccess);
    UploadPlan uploadPlan;
    uploadPlan.m_operations.push_back(makeBufferOperation());
    const std::vector<FrameResourceEntry> entries{
        makeEntry(makeBufferHandle(), 1u)};
    const std::vector<std::byte> payload(64u, std::byte{0x33});
    const std::vector<std::byte> commandBufferBytes(1u);

    const auto result = recorder.record(
        reinterpret_cast<VkCommandBuffer>(
            const_cast<std::byte*>(commandBufferBytes.data())),
        uploadPlan, entries, payload);

    REQUIRE(result.has_value());
    REQUIRE(backend.m_create_count == 1u);
    REQUIRE(backend.m_write_count == 1u);
    REQUIRE(backend.m_last_write_offset == 0u);
    REQUIRE(backend.m_last_write_byte_count == 16u);
    REQUIRE(backend.m_staging_barrier_count == 1u);
    REQUIRE(backend.m_copy_buffer_count == 1u);
    REQUIRE(backend.m_last_destination_buffer
            == reinterpret_cast<VkBuffer>(static_cast<std::uintptr_t>(77u)));
    REQUIRE(backend.m_last_destination_offset == 16u);
    REQUIRE(backend.m_last_copy_byte_count == 16u);
    REQUIRE(recorder.getStagingCount() == 1u);
    REQUIRE(backend.m_staging_bytes[0] == std::byte{0x33});

    recorder.releaseStaging();
    REQUIRE(recorder.getStagingCount() == 0u);
    REQUIRE(backend.m_destroy_count == 1u);
}

TEST_CASE("Upload recorder wraps image copies in layout transitions") {
    FakeUploadBackend backend;
    FakeBackingAccess backingAccess;
    VulkanUploadRecorder recorder(backend, backingAccess);
    UploadPlan uploadPlan;
    uploadPlan.m_operations.push_back(makeImageOperation());
    const std::vector<FrameResourceEntry> entries{makeEntry(makeImageHandle(), 2u)};
    const std::vector<std::byte> payload(320u * 4u * 240u, std::byte{0x44});
    const std::vector<std::byte> commandBufferBytes(1u);

    const auto result = recorder.record(
        reinterpret_cast<VkCommandBuffer>(
            const_cast<std::byte*>(commandBufferBytes.data())),
        uploadPlan, entries, payload);

    REQUIRE(result.has_value());
    REQUIRE(backend.m_copy_image_count == 1u);
    REQUIRE(backend.m_last_destination_image
            == reinterpret_cast<VkImage>(static_cast<std::uintptr_t>(88u)));
    REQUIRE(backend.m_last_row_pitch == 320u * 4u);
    REQUIRE(backend.m_last_texel_byte_size == 4u);
    REQUIRE(backend.m_last_copy_width == 320u);
    REQUIRE(backend.m_last_copy_height == 240u);
    REQUIRE(backend.m_image_barrier_count == 2u);
    REQUIRE(backend.m_barrier_layouts[0].first == VK_IMAGE_LAYOUT_UNDEFINED);
    REQUIRE(backend.m_barrier_layouts[0].second == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
    REQUIRE(backend.m_barrier_layouts[1].first == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
    REQUIRE(backend.m_barrier_layouts[1].second == VK_IMAGE_LAYOUT_GENERAL);
    recorder.releaseStaging();
    REQUIRE(backend.m_destroy_count == 1u);
}

TEST_CASE("Upload recorder releases staging when a target cannot be resolved") {
    FakeUploadBackend backend;
    FakeBackingAccess backingAccess;
    VulkanUploadRecorder recorder(backend, backingAccess);
    UploadPlan uploadPlan;
    uploadPlan.m_operations.push_back(makeBufferOperation());
    uploadPlan.m_operations.push_back(makeImageOperation());
    const std::vector<FrameResourceEntry> entries{makeEntry(makeBufferHandle(), 1u)};
    const std::vector<std::byte> payload(320u * 4u * 240u, std::byte{0x55});
    const std::vector<std::byte> commandBufferBytes(1u);

    const auto result = recorder.record(
        reinterpret_cast<VkCommandBuffer>(
            const_cast<std::byte*>(commandBufferBytes.data())),
        uploadPlan, entries, payload);

    REQUIRE_FALSE(result.has_value());
    REQUIRE(backend.m_copy_buffer_count == 1u);
    REQUIRE(backend.m_destroy_count == 1u);
    REQUIRE(recorder.getStagingCount() == 0u);
}

TEST_CASE("Upload recorder reports staging failures and payload overruns") {
    SECTION("staging allocation fails") {
        FakeUploadBackend backend;
        backend.m_fail_staging = true;
        FakeBackingAccess backingAccess;
        VulkanUploadRecorder recorder(backend, backingAccess);
        UploadPlan uploadPlan;
        uploadPlan.m_operations.push_back(makeBufferOperation());
        const std::vector<FrameResourceEntry> entries{makeEntry(makeBufferHandle(), 1u)};
        const std::vector<std::byte> payload(64u, std::byte{0x66});
        const std::vector<std::byte> commandBufferBytes(1u);
        REQUIRE_FALSE(recorder.record(
            reinterpret_cast<VkCommandBuffer>(const_cast<std::byte*>(commandBufferBytes.data())),
            uploadPlan, entries, payload).has_value());
        REQUIRE(backend.m_copy_buffer_count == 0u);
    }
    SECTION("payload is too small for the declared blob") {
        FakeUploadBackend backend;
        FakeBackingAccess backingAccess;
        VulkanUploadRecorder recorder(backend, backingAccess);
        UploadPlan uploadPlan;
        uploadPlan.m_operations.push_back(makeBufferOperation());
        const std::vector<FrameResourceEntry> entries{makeEntry(makeBufferHandle(), 1u)};
        const std::vector<std::byte> payload(8u, std::byte{0x66});
        const std::vector<std::byte> commandBufferBytes(1u);
        REQUIRE_FALSE(recorder.record(
            reinterpret_cast<VkCommandBuffer>(const_cast<std::byte*>(commandBufferBytes.data())),
            uploadPlan, entries, payload).has_value());
        REQUIRE(backend.m_create_count == 0u);
    }
}
