#version 150

// The autofocus probe's vertex shader on 1.21.5 .. 1.21.9 only (gradle/resources.gradle.kts puts it into
// afprobe.json there). The game's post/screenquad places its quad with the orthographic matrix of ONE buffer that
// every effect chain shares, written when a chain is added to the frame: a 1x1 probe size written there left the
// film passes of the same frame drawn with it (the whole picture one colour). This one covers its 1x1 picture
// without that matrix, and the chain is added with the window's size like the others.

#moj_import <minecraft:projection.glsl>

in vec4 Position;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

out vec2 texCoord;

void main() {
    // ProjMat[3][3] is 1 in every orthographic matrix and OutSize is never negative: both only keep the blocks the
    // pass binds declared in the program.
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.2 * step(0.0, OutSize.x), ProjMat[3][3]);
    texCoord = Position.xy;
}
