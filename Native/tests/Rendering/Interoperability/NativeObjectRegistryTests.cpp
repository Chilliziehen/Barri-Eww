#include "BarriEww/Rendering/Interoperability/NativeObjectRegistry.hpp"

#include <catch2/catch_test_macros.hpp>

#include <cstdint>
#include <memory>

using namespace BarriEww::Rendering::Interoperability;

namespace {

struct RegisteredObject {
    int m_value = 0;
};

} // namespace

TEST_CASE("Opaque tokens pack slot and generation and never expose addresses") {
    std::uint32_t slotIndex = 0u;
    std::uint32_t generation = 0u;
    const std::uint64_t token = NativeObjectRegistry<RegisteredObject>::encodeToken(3u, 7u);
    REQUIRE(NativeObjectRegistry<RegisteredObject>::decodeToken(token, slotIndex, generation));
    REQUIRE(slotIndex == 3u);
    REQUIRE(generation == 7u);

    REQUIRE_FALSE(NativeObjectRegistry<RegisteredObject>::decodeToken(0u, slotIndex, generation));
    REQUIRE_FALSE(
        NativeObjectRegistry<RegisteredObject>::decodeToken(0x0000000200000000ull, slotIndex,
                                                             generation));
    REQUIRE_FALSE(
        NativeObjectRegistry<RegisteredObject>::decodeToken(0x8000000000000001ull, slotIndex,
                                                             generation));
}

TEST_CASE("Registry insert and acquire enforce generation and owner runtime") {
    NativeObjectRegistry<RegisteredObject> registry(4u);
    auto object = std::make_shared<RegisteredObject>();
    object->m_value = 42;

    const auto inserted = registry.insert(object, 11u);
    REQUIRE(inserted.has_value());
    const std::uint64_t token = inserted.value();
    REQUIRE(registry.size() == 1u);

    const auto acquired = registry.acquire(token, 11u);
    REQUIRE(acquired.has_value());
    REQUIRE(acquired.value()->m_value == 42);
    REQUIRE(acquired.value().get() == object.get());

    REQUIRE_FALSE(registry.acquire(token, 12u).has_value());
    REQUIRE_FALSE(registry.acquire(token ^ (1ull << 32u), 11u).has_value());
    REQUIRE_FALSE(registry.acquire(0u, 11u).has_value());
    REQUIRE_FALSE(registry.acquire(token, 0u).has_value());
}

TEST_CASE("Owner release is consumed once and recycled slots change generation") {
    NativeObjectRegistry<RegisteredObject> registry(4u);
    const auto inserted = registry.insert(std::make_shared<RegisteredObject>(), 11u);
    REQUIRE(inserted.has_value());
    const std::uint64_t firstToken = inserted.value();

    REQUIRE(registry.releaseOwner(firstToken, 11u));
    REQUIRE_FALSE(registry.releaseOwner(firstToken, 11u));
    REQUIRE_FALSE(registry.acquire(firstToken, 11u).has_value());
    REQUIRE(registry.size() == 1u);

    registry.collectUnreferenced();
    REQUIRE_FALSE(registry.acquire(firstToken, 11u).has_value());
    REQUIRE(registry.size() == 0u);

    const auto reinserted = registry.insert(std::make_shared<RegisteredObject>(), 11u);
    REQUIRE(reinserted.has_value());
    const std::uint64_t secondToken = reinserted.value();
    REQUIRE((secondToken & 0xFFFFFFFFull) == (firstToken & 0xFFFFFFFFull));
    REQUIRE((secondToken >> 32u) == 2u);
    REQUIRE_FALSE(registry.acquire(firstToken, 11u).has_value());
    REQUIRE(registry.acquire(secondToken, 11u).has_value());
}

TEST_CASE("Registry capacity is bounded and quarantined slots stay dead") {
    NativeObjectRegistry<RegisteredObject> registry(1u);
    const auto inserted = registry.insert(std::make_shared<RegisteredObject>(), 11u);
    REQUIRE(inserted.has_value());
    REQUIRE_FALSE(registry.insert(std::make_shared<RegisteredObject>(), 11u).has_value());

    const std::uint64_t token = inserted.value();
    REQUIRE(registry.quarantineGeneration(token));
    REQUIRE_FALSE(registry.acquire(token, 11u).has_value());
    REQUIRE_FALSE(registry.releaseOwner(token, 11u));

    registry.collectUnreferenced();
    REQUIRE(registry.size() == 0u);
    REQUIRE_FALSE(registry.insert(std::make_shared<RegisteredObject>(), 11u).has_value());
}

TEST_CASE("Registry rejects objects without an owner runtime") {
    NativeObjectRegistry<RegisteredObject> registry(2u);
    REQUIRE_FALSE(registry.insert(nullptr, 11u).has_value());
    REQUIRE_FALSE(registry.insert(std::make_shared<RegisteredObject>(), 0u).has_value());
    REQUIRE(registry.size() == 0u);
}
