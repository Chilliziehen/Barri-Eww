#version 450
// Built-in composite fragment: samples the host frame and writes it back unchanged. Reading
// through an RGBA8 view and writing into a BGRA8 attachment already reorders the bytes, which is
// exactly what a BGRA surface needs from an RGBA host target; a whole-image copy would not do it,
// and swapping the channels here as well would swap them twice.
// Compiled into SampledComposite.frag.spv with:
//   glslc --target-env=vulkan1.3 -O SampledComposite.frag -o SampledComposite.frag.spv

layout(set = 0, binding = 0) uniform sampler2D sourceTexture;
layout(location = 0) in vec2 fragmentUv;
layout(location = 0) out vec4 outputColor;

void main() {
    outputColor = texture(sourceTexture, fragmentUv);
}
