#version 330

// 16-bit photo chain: the finished 16-bit picture copied back to the game's picture (so the screen still shows it)
uniform sampler2D InSampler;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(InSampler, texCoord).rgb, 1.0);
}
