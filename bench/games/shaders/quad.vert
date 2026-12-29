#version 450

layout(push_constant) uniform Batch {
    vec4 view;
    vec4 tint;
} batch;

layout(location = 0) in vec2 position;
layout(location = 1) in vec2 facing;
layout(location = 2) in float size;
layout(location = 3) in vec4 color;
layout(location = 0) out vec4 shade;

const vec2 CORNERS[6] = vec2[](vec2(-1, -1), vec2(1, -1), vec2(1, 1), vec2(-1, -1), vec2(1, 1), vec2(-1, 1));

void main() {
    vec2 corner = CORNERS[gl_VertexIndex] * size;
    vec2 turned = vec2(corner.x * facing.x - corner.y * facing.y, corner.x * facing.y + corner.y * facing.x);
    gl_Position = vec4((position + turned - batch.view.xy) * batch.view.zw, 0, 1);
    shade = color * batch.tint;
}
