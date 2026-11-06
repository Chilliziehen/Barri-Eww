# Mod Skeleton and D9 Step 1 Design

> Status reviewed 2026-11-06: D9.1 is the implemented clear-presentation increment. This document
> describes that Version 1 path and its regression contract, not the complete renderer. The current
> overall architecture and migration rules are
> [ADR-0007](../../../vibe-docs/adr/ADR-0007-DynamicFramePlanningAndUnifiedResources.md) and
> [arch/README](../../../vibe-docs/arch/README.md). Existing Version 1 ABI contracts remain unchanged.

## Scope

This increment established the independent `Mod/` Fabric module and implements only
ADR-0006 D9 step 1: Native owns the Minecraft surface swapchain, clears every
acquired image to one compile-time fixed color, and presents it. Minecraft world,
hand, HUD, and GUI rendering continue unchanged. The Minecraft blit is suppressed,
so none of that content reaches the window in this step.

This legacy-path scope does not import or composite the host color texture, cancel world
rendering, materialize a graph module, create a presentation graphics pipeline, or
resolve Native symbols in `Mod/`.

## Governing Decisions

- This fixed clear-presentation coordinator uses fixed state transitions and O(1)
  Native calls. Its successful steady-state Java path performs no graph
  interpretation, symbol lookup, Java heap allocation, or logging. This local
  performance contract does not prohibit the dynamic Core frame work specified by
  ADR-0007: `Prepare`, access freezing, graph analysis, resource resolution,
  `BuildTasks`, and command recording. FFM symbols are still resolved ahead of use.
- `Mod/` is the production integration module that references Fabric, Minecraft,
  Mixin, and Minecraft-owned LWJGL host types; the standalone Core demo has its own
  host bootstrap. Core owns FFM binding and Native status translation. Native owns the
  swapchain and frame synchronization.
- ADR-0006 D1 and D10 make takeover a generation-level commitment. A generation is
  intercepted only after all readiness checks, Native runtime creation, and a
  successful priming clear frame succeed.
  Once intercepted, the same generation never calls Minecraft swapchain methods.
- The D9 increment uses the ADR-0006 D6 independent-submit model. Native submits on
  the exact graphics queue borrowed from Minecraft and presents on that same queue.

## Module and Build Structure

`Mod/` is an independent Java 25 Gradle build using fabric-loom. It locks Minecraft
26.2 and the matching Fabric Loader and Fabric API versions. Its client run
configuration always includes `--enable-native-access=ALL-UNNAMED`.

The Mod build consumes two explicit artifacts:

1. The previously assembled Core jar, used as a file dependency and included in the
   remapped Mod jar.
2. The matching `BarriEwwNativeFfm` shared library, embedded under an
   operating-system and architecture-specific resource path.

The root build scripts preserve the fixed `Native -> Core -> Mod` order and pass the
absolute artifact paths plus the existing configuration/backend/threading variant
properties to Mod. Mod `assemble` fails before packaging if either artifact is
missing or does not match a supported platform. Mod `test` remains runnable with a
fake presentation runtime and does not load Vulkan.

At client initialization, Mod extracts the embedded shared library once to a
content-hash-named temporary location. The resulting absolute path is passed to
Core. Windows cleanup is registered for JVM exit because a loaded DLL cannot be
deleted while the process is alive.

## Core and Native Interface Extension

The host-neutral presentation binding is in Core `main`; moving it from `demo` was
part of this increment. The standalone demo retains its imports and observable
behavior. No Fabric or Minecraft type enters Core. Unit and binding tests live in
`src/test`; the real Native presentation integration test remains in `src/demoTest`
and runs through `demoTest`. `nativeIntegrationTest` separately runs the tagged
backend-neutral tests in `src/test`.

`VulkanPresentationRuntime` gains
`submitAndPresentClearFrame(const float clearColor[3])`. It requires an open frame,
records the existing fixed clear command into the command buffer selected by the
open frame's slot and image, then delegates to `submitAndPresentFrame`. Existing
`presentClearFrame` remains and becomes the composition of `beginFrame` followed by
the new method, preserving standalone behavior.

`NativePresentationRuntimeBoundary` adds the additive Version 1 C symbol
`barriEwwSubmitAndPresentClearFrameVersion1`. It accepts the opaque runtime address,
three clear-color scalars, and the existing fixed submit-result output record. The
entry point is non-critical, contains all C++ exceptions, validates the open-frame
precondition, and adds no Minecraft or Vulkan struct to the ABI.

Core resolves the new symbol once when `NativePresentationRuntime` is created. For
Mod's hot path, Core owns reusable fixed-layout begin/metrics/submit segments in the
runtime's confined Arena. `beginFrameStatus` and `submitAndPresentClearFrame` return
enum singletons and do not create a per-frame Arena, record, or `Optional`. Existing
metrics-bearing methods remain available for the standalone demo.

This Version 1 clear path records its fixed clear command for the acquired frame;
it is not a whole-graph prerecorded-command mechanism. Its runtime address and
submit result do not carry a `FramePlan`, `RenderTask`, material table, or arbitrary
resource accesses. Future dynamic world submission needs an explicit versioned
interface and the `GraphOutput` handoff described by ADR-0007 and ADR-0006; it must
not reinterpret this entry point's established contract.

## Device Capability Negotiation and Handle Extraction

`VulkanBackendMixin` intercepts the argument set immediately before Minecraft calls
its private device creator. It queries and adds `bufferDeviceAddress` through
Minecraft's `VulkanFeature` mechanism when supported. Dynamic rendering is already
part of Minecraft 26.2's required feature set and is verified rather than duplicated.
The negotiation result is retained for the subsequently created Vulkan device; a
missing required feature leaves takeover unready without throwing from a non-Vulkan
path.

`GpuDeviceAccessor` exposes the private `GpuDevice.backend` field. Handle extraction
starts from `RenderSystem.getDevice()`, returns lazily when the backend is not a
`VulkanDevice`, and otherwise borrows:

- instance and physical-device addresses from the LWJGL parent chain;
- logical-device address;
- graphics queue address and family index;
- `VulkanGpuSurface`'s borrowed surface handle.

The D9 implementation requires graphics and present to be the same queue and passes
that queue in both Core bootstrap fields. A mismatch fails readiness before takeover.

## Backend Takeover Points

All presentation interception occurs in `VulkanGpuSurface`, not in the outer
`GpuSurface` wrapper. This is required by the verified Minecraft 26.2 state machine:

- after backend `acquireNextTexture` returns, `GpuSurface` sets
  `hasImageAcquired = true`;
- after backend `blitFromTexture` returns, it sets `hasBlittedTexture = true`;
- outer `present` requires both values and clears `hasImageAcquired` after the backend
  present returns.

Keeping those wrapper methods intact makes both `Minecraft.renderFrame` calls to
`isAcquired()` true and satisfies `GpuSurface.present()`'s blit precondition without
forging private wrapper state.

`VulkanGpuSurfaceMixin` delegates policy to one
`PresentationTakeoverCoordinator` and applies these backend hooks:

- `configure` HEAD: prepare and prime a complete Native generation. Cancel
  Minecraft's method only after that generation is committed, or while a failed
  retirement requires terminal interception to preserve exclusive ownership.
- `acquireNextTexture` HEAD: when taken over, call Core `beginFrameStatus` and cancel
  the Minecraft backend acquire.
- `blitFromTexture` HEAD: when taken over, cancel as an empty backend operation. The
  outer wrapper still completes its state transition.
- `present` HEAD: when taken over, call Core `submitAndPresentClearFrame` and cancel
  the Minecraft backend present.
- `close` HEAD: close the Native runtime before allowing Minecraft to destroy its own
  semaphores and surface.

The mixin also reflects Native `Suboptimal` and `RecreateRequired` outcomes through
the backend's existing suboptimal signal so Minecraft re-enters `configure`.

## Readiness and Generation Lifecycle

Before intercepting each `configure`, the coordinator verifies:

- the active backend is Vulkan;
- required device capability negotiation succeeded;
- borrowed instance/device/surface/queue handles are nonzero;
- graphics and present use the same queue and family;
- the host main color texture and view are nonnull and have a color format,
  copy-source/texture-binding usage, positive single-layer two-dimensional shape, and
  one valid base mip;
- the embedded Native library is loaded and a Native runtime can be created for the
  requested nonzero extent.

The D9 step 1 clear path does not import or read the host texture, so its readiness is
deliberately independent of the requested configure extent. MC26.2 calls backend
`configure` with the new window extent before `GameRenderer.render` resizes
`mainRenderTarget`; there is no second backend configure after that resize. Native
runtime creation therefore uses the requested configuration extent while the static
host check may observe the preceding positive texture extent. D9 step 2 and later must
add exact imported-texture extent validation after target resize or an equivalent host
generation notification; this staged rule does not weaken ADR-0006 D8.2 composition.

On initial configuration there is no Minecraft swapchain. On resize, the coordinator
first safely retires the old Native runtime, then creates a candidate for the new
extent, acquires and submits a priming clear frame, and commits takeover only after
that succeeds. A candidate failure permits Minecraft to own the replacement
generation only after all Native state has been safely retired. If close/drain fails
and ownership is uncertain, the coordinator retains terminal interception rather
than allowing both owners to use the same surface.

`SurfaceUnavailable` and `RecreateRequired` mark the backend suboptimal and skip the
unavailable frame as allowed by ADR-0006 D10. An unrecoverable post-takeover failure
stores its complete context, requests reconfiguration, and sets delayed fallback. At
the next `configure`, the coordinator retires Native state before allowing Minecraft
to resume. It retains the failed runtime until that retirement; it does not invoke
the vanilla acquire, blit, or present methods in the failed Native generation.
Retirement failure keeps interception active. Successful frames do not log.

The clear color is a compile-time constant chosen to be visually distinct from
Minecraft loading and menu backgrounds. It is not a runtime option.

## Error and Ownership Rules

Core continues to map Native operation results to checked exceptions on slow failure
paths. Mod presents those failures and does not duplicate numeric status mappings.
FFM documentation states thread confinement and ownership on every new boundary
method. Native owns runtime, swapchain, image views, command buffers, fences, and
semaphores; Minecraft owns and outlives the borrowed instance, physical device,
logical device, queue, and surface.

Teardown order is:

1. stop accepting intercepted frames;
2. close and drain the Native presentation runtime;
3. let `VulkanGpuSurface.close` destroy Minecraft semaphores and surface;
4. let Minecraft later destroy device and instance.

Generation replacement requires successful retirement; uncertain ownership keeps
terminal interception. Final application shutdown currently differs: the existing
non-cancellable close hook logs a checked close failure, consumes the address once,
and allows Minecraft teardown to continue. It does not prove GPU completion after a
failed drain. Future dynamic integration must explicitly handle this failure before
claiming safe retirement of shared world resources; it must not silently reinterpret
Version 1 destroy or retry its consumed address. This presentation generation is
separate from a world frame slot, logical-resource generation, and descriptor epoch.

## Testing and Acceptance

The original implementation used test-driven development. The following is its
regression and visible-acceptance contract; this documentation revision does not
claim a new execution of these suites or acceptance of the dynamic world renderer.

Native Catch2 coverage adds exact assertions for clear submission with and without an
open frame, fixed color recording, successful delegation, every new boundary error
result, and exception containment. Existing presentation and GPU tests remain green.

Core JUnit coverage verifies that moving the binding to `main` does not alter the
standalone API, that the new symbol is resolved, that the fixed output record is
decoded correctly, and that the status-only path reuses storage. The real FFM
integration task invokes the new entry point with rejected arguments and asserts the
exact operation result.

Mod JUnit coverage uses a fake runtime factory to verify the readiness truth table,
initial priming before takeover, backend method ordering, resize success, safely
retired resize failure returning to Minecraft, delayed fallback, terminal retirement
failure, non-Vulkan lazy behavior, and teardown order. Mixin
classes remain thin so policy coverage resides in ordinary Java classes.

Regression commands include the Release Native test target and executable, Core
tests and real FFM integration, and Mod tests plus remapped assembly. The visible
Fabric client acceptance checks:

1. the window displays only the fixed clear color;
2. world and GUI rendering continue without reaching the swapchain;
3. repeated resize and minimize/restore continue presenting;
4. normal client exit produces no crash, Vulkan validation failure, or leaked-runtime
   diagnostic.

These tests may assert that this fixed clear coordinator has no graph module; they
must not assert that the complete renderer performs no per-frame graph work or
command recording. ADR-0006 D2 records the backend-layer interception and preserved
outer `GpuSurface` state-machine result.
