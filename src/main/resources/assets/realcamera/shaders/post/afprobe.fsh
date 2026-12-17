#version 330

// Autofocus depth probe (AutoFocus.java): the raw depth under the + mark, its 32 bits packed into one RGBA8 pixel
// (each byte exact as k / 255), so the CPU can read it back from a colour picture.
uniform sampler2D MainDepthSampler;

layout(std140) uniform AfProbe {
    vec4 Probe;   // xy the + mark (texture coordinates, origin bottom-left)
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    uint b = floatBitsToUint(texture(MainDepthSampler, Probe.xy).r);
    fragColor = vec4(float(b & 255u), float((b >> 8) & 255u), float((b >> 16) & 255u), float(b >> 24)) / 255.0;
}
