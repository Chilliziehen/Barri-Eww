#version 450
// Test fixture: the same viewport-covering triangle as FullscreenTriangle.vert, plus the
// fragment UV so a sampling fragment shader can read the whole source image.
// Compiled into FullscreenTriangleUv.vert.spv with:
//   glslc --target-env=vulkan1.3 -O FullscreenTriangleUv.vert -o FullscreenTriangleUv.vert.spv

layout(location = 0) out vec2 fragmentUv;

void main() {
    const vec2 positions[3] = vec2[3](vec2(-1.0, -1.0), vec2(3.0, -1.0), vec2(-1.0, 3.0));
    const vec2 position = positions[gl_VertexIndex];
    gl_Position = vec4(position, 0.0, 1.0);
    fragmentUv = position * 0.5 + 0.5;
}
