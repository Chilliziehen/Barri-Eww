#include "BarriEww/Rendering/Interoperability/RenderingRuntime.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstddef>
#include <memory>

using namespace BarriEww::Rendering::Interoperability;

namespace {

RuntimeCreate makeCreate() {
    RuntimeCreate create;
    create.m_instance_handle = 1u;
    create.m_physical_device_handle = 2u;
    create.m_logical_device_handle = 3u;
    create.m_graphics_queue_handle = 4u;
    create.m_device_generation = 7u;
    create.m_host_owner_generation = 8u;
    create.m_worker_count = 1u;
    create.m_queue_capacity = 4u;
    create.m_maximum_frames_in_flight = 2u;
    create.m_enabled_api_version = 14u;
    create.m_maximum_tasks_per_execution = 8u;
    create.m_maximum_input_bytes = 65536u;
    create.m_maximum_resource_count = 16u;
    create.m_shutdown_timeout_nanoseconds = 1000000u;
    return create;
}

RuntimeLimits makeLimits() {
    RuntimeLimits limits;
    limits.m_foundation_limits = {4u, 16u, 32u, 2u, 8u, 65536u, 65536u, 2u, 1u, 2u, 1u, 65536u};
    limits.m_maximum_receipt_count = 8u;
    limits.m_maximum_descriptor_count = 32u;
    limits.m_maximum_barrier_count = 16u;
    return limits;
}

} // namespace

TEST_CASE("Library shutdown refuses new runtimes until live ones are gone") {
    REQUIRE_FALSE(RenderingRuntime::isLibraryShuttingDown());
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == 0u);

    auto runtime = RenderingRuntime::create(makeCreate(), makeLimits());
    REQUIRE(runtime.has_value());
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == 1u);

    RenderingRuntime::beginLibraryShutdown();
    REQUIRE(RenderingRuntime::isLibraryShuttingDown());

    auto rejected = RenderingRuntime::create(makeCreate(), makeLimits());
    REQUIRE_FALSE(rejected.has_value());
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == 1u);

    REQUIRE(runtime.value()->close());
    REQUIRE_FALSE(runtime.value()->close());
    runtime = std::unexpected("released");
    RenderingRuntime::getRuntimeRegistry().collectUnreferenced();
    REQUIRE(RenderingRuntime::getLiveRuntimeCount() == 0u);

    REQUIRE_FALSE(RenderingRuntime::create(makeCreate(), makeLimits()).has_value());
}
