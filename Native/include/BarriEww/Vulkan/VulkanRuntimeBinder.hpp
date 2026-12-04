#pragma once

#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"
#include "BarriEww/Vulkan/VulkanBackingAccess.hpp"
#include "BarriEww/Vulkan/VulkanCommandBackend.hpp"
#include "BarriEww/Vulkan/VulkanDescriptorAllocator.hpp"
#include "BarriEww/Vulkan/VulkanExecutionBackendFactory.hpp"
#include "BarriEww/Vulkan/VulkanFrameOutputReader.hpp"
#include "BarriEww/Vulkan/VulkanImageStateCache.hpp"
#include "BarriEww/Vulkan/VulkanImageAllocator.hpp"
#include "BarriEww/Vulkan/VulkanPipelineAllocator.hpp"
#include "BarriEww/Vulkan/VulkanResourceDriver.hpp"
#include "BarriEww/Vulkan/VulkanSamplerBackend.hpp"
#include "BarriEww/Vulkan/VulkanUploadBackend.hpp"

#include <cstdint>
#include <memory>

namespace BarriEww {

/**
 * @note ThreadSafety: Owner thread only; bind before the first realize/enqueue call.
 * Attaches the whole Vulkan path to one runtime: the resource manager (buffer/image driver), the
 * upload executor and the execution backend factory. Every backend is injected, so tests bind fakes
 * and the production host binds the device implementations; the binder never constructs Vulkan
 * objects itself and never guesses that a handle is real.
 *
 * @warning MemoryOwnership: The binder must outlive the runtime; the runtime keeps non-owning
 * appendages (manager, executor, factory) whose objects live here.
 */
class VulkanRuntimeBinder {
public:
    VulkanRuntimeBinder(VulkanBufferAllocator& bufferAllocator,
                        VulkanImageAllocator& imageAllocator,
                        VulkanCommandBackend& commandBackend, VulkanUploadBackend& uploadBackend,
                        VulkanDescriptorBackend& descriptorBackend,
                        VulkanSamplerBackend& samplerBackend,
                        VulkanPipelineBackend& pipelineBackend, VkQueue queue,
                        std::uint32_t queueFamilyIndex, std::uint64_t deviceGeneration,
                        VkDevice logicalDevice = VK_NULL_HANDLE);

    ~VulkanRuntimeBinder();

    VulkanRuntimeBinder(const VulkanRuntimeBinder&) = delete;
    VulkanRuntimeBinder& operator=(const VulkanRuntimeBinder&) = delete;

    /**
     * @param Rendering::Interoperability::RenderingRuntime& runtime Runtime to attach to
     * @return bool Whether the runtime accepted every attachment
     */
    bool bind(Rendering::Interoperability::RenderingRuntime& runtime);

    /**
     * @return VulkanResourceDriver& Driver backing the frame tables
     */
    [[nodiscard]] VulkanResourceDriver& getResourceDriver() noexcept;

    /**
     * @return VulkanImageStateCache& Layout state shared by every execution this runtime records
     */
    [[nodiscard]] VulkanImageStateCache& getImageStateCache() noexcept;

private:
    VulkanBufferAllocator& m_buffer_allocator;
    VulkanImageAllocator& m_image_allocator;
    VulkanCommandBackend& m_command_backend;
    VulkanUploadBackend& m_upload_backend;
    VulkanDescriptorBackend& m_descriptor_backend;
    VulkanSamplerBackend& m_sampler_backend;
    VulkanPipelineBackend& m_pipeline_backend;
    VkQueue m_queue;
    std::uint32_t m_queue_family_index;
    std::uint64_t m_device_generation;
    VkDevice m_logical_device;
    // Declaration order matters: the driver outlives the manager, the factory outlives the backend.
    std::unique_ptr<VulkanResourceDriver> m_resource_driver;
    std::unique_ptr<Rendering::Interoperability::VulkanResourceManager> m_resource_manager;
    std::unique_ptr<UploadExecutor> m_upload_executor;
    std::unique_ptr<VulkanImageStateCache> m_image_state_cache;
    std::unique_ptr<VulkanExecutionBackendFactory> m_execution_backend_factory;
    std::unique_ptr<VulkanFrameOutputReader> m_frame_output_reader;
};

} // namespace BarriEww
