#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Vulkan/VkDeviceBufferAllocator.hpp"
#include "BarriEww/Vulkan/VkDeviceCommandBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceDescriptorBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceImageAllocator.hpp"
#include "BarriEww/Vulkan/VkDevicePipelineBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceSamplerBackend.hpp"
#include "BarriEww/Vulkan/VkDeviceUploadBackend.hpp"
#include "BarriEww/Vulkan/VulkanRuntimeBinder.hpp"

#include <cstdint>
#include <expected>
#include <memory>
#include <string_view>

namespace BarriEww {

/**
 * @note ThreadSafety: Owner thread only; build after the device exists and tear down after every
 * runtime that used it was drained and destroyed.
 * Real-handle composition of the whole Vulkan path: the device allocators, the command, upload,
 * descriptor and pipeline backends, and the binder that attaches them to a runtime. The caller
 * hands in handles it already created and verified; nothing here guesses that a handle is real.
 *
 * @warning MemoryOwnership: Every Vulkan handle is borrowed. This object must outlive the runtimes
 * it attaches to, and the handles must stay alive until it is destroyed.
 */
class VulkanDeviceRuntimeBinding
    : public Rendering::Interoperability::RuntimeDeviceOwner {
public:
    /**
     * @param VkPhysicalDevice physicalDevice Borrowed physical device
     * @param VkDevice logicalDevice Borrowed logical device
     * @param VkQueue graphicsQueue Borrowed queue that executes uploads and submissions
     * @param std::uint32_t graphicsQueueFamily Family index of the borrowed queue
     * @param std::uint64_t deviceGeneration Device generation stamped on every submission
     * @return std::expected<std::unique_ptr<VulkanDeviceRuntimeBinding>, std::string_view>
     *         Bound chain, or a stable reason when a required handle is missing
     */
    [[nodiscard]] static std::expected<std::unique_ptr<VulkanDeviceRuntimeBinding>,
                                       std::string_view>
    create(VkPhysicalDevice physicalDevice, VkDevice logicalDevice, VkQueue graphicsQueue,
           std::uint32_t graphicsQueueFamily, std::uint64_t deviceGeneration);

    ~VulkanDeviceRuntimeBinding() override;

    VulkanDeviceRuntimeBinding(const VulkanDeviceRuntimeBinding&) = delete;
    VulkanDeviceRuntimeBinding& operator=(const VulkanDeviceRuntimeBinding&) = delete;

    /**
     * @param Rendering::Interoperability::RenderingRuntime& runtime Runtime to attach to
     * @return bool Whether the runtime accepted every attachment
     */
    bool attachTo(Rendering::Interoperability::RenderingRuntime& runtime);

    /**
     * @return VulkanRuntimeBinder& Binder that owns the attached managers
     */
    [[nodiscard]] VulkanRuntimeBinder& getBinder() noexcept;

    /**
     * @note ThreadSafety: Runs on the creating thread inside RenderingRuntime::create.
     * Hook adapter matching Rendering::Interoperability::RuntimeBackendAttachment so the host can
     * install it together with a pointer to this binding.
     *
     * @param Rendering::Interoperability::RenderingRuntime& runtime Runtime to attach to
     * @param void* context Pointer to the VulkanDeviceRuntimeBinding to attach
     * @return bool Whether the runtime accepted every attachment
     */
    static bool attachWithContext(Rendering::Interoperability::RenderingRuntime& runtime,
                                 void* context);

    [[nodiscard]] std::expected<std::uint64_t, std::string_view> importExternalImage(
        std::uintptr_t imageHandle, std::uint32_t aspectMask,
        std::uint32_t initialLayout) override;

    [[nodiscard]] std::expected<std::uint64_t, std::string_view> importExternalBuffer(
        std::uintptr_t bufferHandle, std::uint64_t byteSize) override;

private:
    VulkanDeviceRuntimeBinding(VkPhysicalDevice physicalDevice, VkDevice logicalDevice,
                               VkQueue graphicsQueue, std::uint32_t graphicsQueueFamily,
                               std::uint64_t deviceGeneration);

    // Declaration order matters: the backends outlive the binder, the binder outlives the managers
    // it moves into the runtime.
    VkDeviceBufferAllocator m_buffer_allocator;
    VkDeviceImageAllocator m_image_allocator;
    VkDeviceCommandBackend m_command_backend;
    VkDeviceUploadBackend m_upload_backend;
    VkDeviceDescriptorBackend m_descriptor_backend;
    VkDeviceSamplerBackend m_sampler_backend;
    VkDevicePipelineBackend m_pipeline_backend;
    VulkanRuntimeBinder m_binder;
};

} // namespace BarriEww
