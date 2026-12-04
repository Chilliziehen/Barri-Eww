# Barri-Eww Native — C++ rendering backend (spec §3).
#
# Build system lives inside the module (spec §3.1); the repo root has no build system.
# All platform / feature differences are expressed as compile-time switches injected as
# macros (spec §3.2 / §3.3), never as runtime feature detection (T0[1]).

cmake_minimum_required(VERSION 4.4)

project(BarriEwwNative
    VERSION 0.1.0
    DESCRIPTION "Barri-Eww native rendering backend"
    LANGUAGES CXX)

# ── Language standard (spec §3.1): C++23, required, no compiler extensions ─────────────
set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# All sources are UTF-8; force MSVC to read/emit UTF-8 regardless of the system
# codepage (silences C4819 on non-UTF-8 locales).
add_compile_options("$<$<CXX_COMPILER_ID:MSVC>:/utf-8>")

# ── Compile-time feature / platform switches (spec §3.3 registry) ──────────────────────
# These are injected as macros below and consumed via #if in product code.
option(THREADED_RECORDING            "Enable multithreaded command recording"          ON)
option(BARRIEWW_BACKEND_VULKAN       "Enable the Vulkan backend (MVP)"                 ON)
option(BARRIEWW_BACKEND_DX12         "Enable the DX12 backend (non-MVP placeholder)"   OFF)
option(BARRIEWW_BACKEND_METAL        "Enable the Metal backend (non-MVP placeholder)"  OFF)
option(BARRIEWW_LOGGING              "Enable the logging system"                       ON)
option(BARRIEWW_CRITICAL_HOTPATH_LOG "Allow log I/O on the command-recording hot path" OFF)

# ── Build-orchestration options (registered in §3.3 as the "build" dimension) ──────────
# They only affect what CMake builds, not compiled-in product behavior, so they are NOT
# injected as product #if macros (spec §3.3 dimension note).
option(BARRIEWW_BUILD_TESTS    "Build Native unit tests (Catch2)"        ON)
option(BARRIEWW_ENABLE_COVERAGE "Instrument for coverage (GCC/Clang)"    OFF)
option(BARRIEWW_GPU_FRAME_METRICS "Compile GPU timestamp frame metrics" OFF)

# Switch dependency validation at configure time (spec §3.3): hot-path logging is
# meaningless without the logging system.
if(BARRIEWW_CRITICAL_HOTPATH_LOG AND NOT BARRIEWW_LOGGING)
    message(FATAL_ERROR
        "BARRIEWW_CRITICAL_HOTPATH_LOG=ON requires BARRIEWW_LOGGING=ON (spec §3.3).")
endif()

# ── Internal static implementation target ───────────────────────────────────────────────
add_library(BarriEwwNative STATIC)
set_target_properties(BarriEwwNative PROPERTIES
    POSITION_INDEPENDENT_CODE ON
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN ON)

target_sources(BarriEwwNative
    PRIVATE
        src/BuildConfiguration.cpp
        # BECS command-stream format layer (ADR-0002): backend-neutral core, always built.
        src/CommandStream/CommandStreamValidator.cpp
        src/CommandStream/CommandStreamModuleValidator.cpp
        src/CommandStream/CommandStreamDisassembler.cpp
        src/CommandStream/CommandStreamBufferHandleTableValidator.cpp
        src/CommandStream/CommandStreamBarrierBatchTableValidator.cpp
        src/CommandStream/CommandStreamShaderModuleTableValidator.cpp
        src/CommandStream/CommandStreamPipelineHandleTableValidator.cpp
        src/CommandStream/CommandStreamImageHandleTableValidator.cpp
        src/CommandStream/CommandStreamImageViewHandleTableValidator.cpp
        src/CommandStream/CommandStreamRenderingTemplateTableValidator.cpp
        src/CommandStream/CommandStreamGraphicsPipelineTableValidator.cpp
        src/Interoperability/NativeCommandStreamModuleValidationOperation.cpp
        src/Rendering/Interoperability/RenderingRequestDecoder.cpp
        src/Rendering/Interoperability/RenderingResponseEncoder.cpp
        src/Rendering/Interoperability/ExecutionCoordinator.cpp
        src/Rendering/Interoperability/RenderingCommandStream.cpp
        src/Rendering/Interoperability/RealizationConsistency.cpp
        src/Rendering/Interoperability/UploadPlan.cpp
        src/Rendering/Interoperability/VulkanResourceManager.cpp
        src/Rendering/Interoperability/RenderingRuntime.cpp
        src/Rendering/Interoperability/RenderingRuntimeBoundary.cpp)

target_include_directories(BarriEwwNative
    PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}/include)

# Inject each enabled switch as a =1 macro so `#if THREADED_RECORDING` works, and leave
# disabled switches undefined so no runtime branch or dead code survives (T0[1]).
foreach(featureSwitch
        THREADED_RECORDING
        BARRIEWW_BACKEND_VULKAN
        BARRIEWW_BACKEND_DX12
        BARRIEWW_BACKEND_METAL
        BARRIEWW_LOGGING
        BARRIEWW_CRITICAL_HOTPATH_LOG
        BARRIEWW_GPU_FRAME_METRICS)
    if(${featureSwitch})
        target_compile_definitions(BarriEwwNative PUBLIC ${featureSwitch}=1)
    endif()
endforeach()

# ── Vulkan backend (spec §3.3 BARRIEWW_BACKEND_VULKAN) ─────────────────────────────────
# Only linked when the Vulkan backend is enabled; the backend receives its device/queues
# from the Java/FFM layer (ADR-0001), so no windowing/surface libraries are pulled in.
if(BARRIEWW_BACKEND_VULKAN)
    find_package(Vulkan REQUIRED)
    target_sources(BarriEwwNative
        PRIVATE
            src/Vulkan/VulkanBufferMapping.cpp
            src/Vulkan/VkDeviceBufferAllocator.cpp
            src/Vulkan/VulkanImageMapping.cpp
            src/Vulkan/VulkanCapabilityMapping.cpp
            src/Vulkan/VulkanDeviceCapabilityProvider.cpp
            src/Vulkan/VulkanCommandPool.cpp
            src/Vulkan/VulkanUploadRecorder.cpp
            src/Vulkan/VkDeviceUploadBackend.cpp
            src/Vulkan/VulkanUploadExecutor.cpp
            src/Vulkan/VulkanExecutionBackend.cpp
            src/Vulkan/VulkanSlotResolver.cpp
            src/Vulkan/RenderingCommandDispatcher.cpp
            src/Vulkan/VulkanDescriptorMapping.cpp
            src/Vulkan/VulkanDescriptorAllocator.cpp
            src/Vulkan/VulkanSamplerMapping.cpp
            src/Vulkan/VulkanSamplerAllocator.cpp
            src/Vulkan/VkDeviceSamplerBackend.cpp
            src/Vulkan/VulkanPipelineMapping.cpp
            src/Vulkan/VulkanPipelineAllocator.cpp
            src/Vulkan/VulkanBatchCommandRecorder.cpp
            src/Vulkan/VkDeviceCommandSink.cpp
            src/Vulkan/VkDeviceDescriptorBackend.cpp
            src/Vulkan/VkDevicePipelineBackend.cpp
            src/Vulkan/VulkanExecutionBackendFactory.cpp
            src/Vulkan/VulkanRuntimeBinder.cpp
            src/Vulkan/VulkanDeviceRuntimeBinding.cpp
            src/Vulkan/VulkanFrameOutputReader.cpp
            src/Vulkan/VkDeviceScopeAttachmentFactory.cpp
            src/Vulkan/VkDeviceCommandBackend.cpp
            src/Vulkan/VkDeviceImageAllocator.cpp
            src/Vulkan/VulkanResourceDriver.cpp
            src/Vulkan/VulkanContext.cpp
            src/Vulkan/VulkanBufferTable.cpp
            src/Vulkan/CommandBufferRecorder.cpp
            src/Vulkan/VulkanFrameLoop.cpp
            src/Vulkan/VulkanPipelineTable.cpp
            src/Vulkan/VulkanImageTable.cpp
            src/Vulkan/VulkanImageViewTable.cpp
            src/Vulkan/VulkanGraphicsPipelineTable.cpp
            src/Vulkan/VulkanPresentationRuntime.cpp)
    # The Vulkan implementation is chosen by whoever links a final artifact, never by this static
    # library: the host may publish MoltenVK directly (macOS) instead of the Khronos loader, and a
    # library that carries its own implementation cannot use the host's handles.
    target_include_directories(BarriEwwNative PUBLIC ${Vulkan_INCLUDE_DIRS})
endif()

# ── Java-loadable FFM shared boundary (spec §3.6 / §6.6) ────────────────────────────────
add_library(BarriEwwNativeFfm SHARED
    src/Interoperability/NativeCommandStreamModuleValidationBoundary.cpp
    src/Interoperability/NativeRenderingRuntimeBoundary.cpp)

# The presentation runtime FFM boundary is inherently Vulkan/swapchain (ADR-0004), so it is
# only compiled into the shared library when the Vulkan backend is enabled.
if(BARRIEWW_BACKEND_VULKAN)
    target_sources(BarriEwwNativeFfm
        PRIVATE
            src/Interoperability/NativePresentationRuntimeBoundary.cpp)
endif()

target_include_directories(BarriEwwNativeFfm
    PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}/include)

target_link_libraries(BarriEwwNativeFfm
    PRIVATE
        BarriEwwNative)

# The shared boundary must call the Vulkan implementation the host already published, so on macOS it
# leaves the Vulkan entry points unresolved and binds them at load time; elsewhere the host uses the
# Khronos loader, which the library links normally.
if(BARRIEWW_BACKEND_VULKAN)
    if(APPLE)
        target_link_options(BarriEwwNativeFfm PRIVATE "LINKER:-undefined,dynamic_lookup")
    else()
        target_link_libraries(BarriEwwNativeFfm PRIVATE Vulkan::Vulkan)
    endif()
endif()

target_compile_definitions(BarriEwwNativeFfm
    PRIVATE
        BARRIEWW_NATIVE_FFM_EXPORTS=1)

set_target_properties(BarriEwwNativeFfm PROPERTIES
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN ON
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/ffm"
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/ffm"
    ARCHIVE_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/ffm")

foreach(configurationName Debug Release RelWithDebInfo MinSizeRel)
    string(TOUPPER "${configurationName}" configurationNameUpper)
    set_target_properties(BarriEwwNativeFfm PROPERTIES
        RUNTIME_OUTPUT_DIRECTORY_${configurationNameUpper} "${CMAKE_BINARY_DIR}/ffm"
        LIBRARY_OUTPUT_DIRECTORY_${configurationNameUpper} "${CMAKE_BINARY_DIR}/ffm"
        ARCHIVE_OUTPUT_DIRECTORY_${configurationNameUpper} "${CMAKE_BINARY_DIR}/ffm")
endforeach()

# ── Coverage instrumentation (spec §4.5 gate: Native >= 90%) ───────────────────────────
if(BARRIEWW_ENABLE_COVERAGE)
    if(CMAKE_CXX_COMPILER_ID MATCHES "GNU|Clang")
        target_compile_options(BarriEwwNative PUBLIC --coverage -O0 -g)
        target_link_options(BarriEwwNative PUBLIC --coverage)
    else()
        message(WARNING "BARRIEWW_ENABLE_COVERAGE is only supported on GCC/Clang; ignored.")
    endif()
endif()

# ── Tests (spec §4.1) ──────────────────────────────────────────────────────────────────
if(BARRIEWW_BUILD_TESTS)
    enable_testing()
    add_subdirectory(tests)
endif()
