#version 450
// Test fixture: samples one texture and writes it back with red and blue exchanged. A whole-image
// copy cannot do this, so the composite path needs it whenever the host colour target and the
// surface disagree about channel order (RGBA host target, BGRA swapchain).
// Compiled into SampledSwapChannels.frag.spv with:
//   glslc --target-env=vulkan1.3 -O SampledSwapChannels.frag -o SampledSwapChannels.frag.spv

layout(set = 0, binding = 0) uniform sampler2D sourceTexture;
layout(location = 0) in vec2 fragmentUv;
layout(location = 0) out vec4 outputColor;

void main() {
    const vec4 sampled = texture(sourceTexture, fragmentUv);
    outputColor = vec4(sampled.b, sampled.g, sampled.r, sampled.a);
}
