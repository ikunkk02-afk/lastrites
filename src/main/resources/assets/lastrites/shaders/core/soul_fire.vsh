#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
flat out int motif;
flat out int palette;
flat out float age;
flat out float opacity;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    motif = int(Color.r * 255.0 + 0.5);
    palette = int(Color.g * 255.0 + 0.5);
    age = Color.b;
    opacity = Color.a;
}
