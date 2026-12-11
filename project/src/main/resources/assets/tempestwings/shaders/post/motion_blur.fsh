#version 330

uniform sampler2D InSampler;

layout(std140) uniform Params {
    vec4 Value;
};

in vec2 texCoord;

out vec4 fragColor;

// Value.xy: how far the picture moved, in texture coordinates
void main() {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float t = float(i) / 11.0 - 0.5;
        sum += texture(InSampler, clamp(texCoord + Value.xy * t, 0.0, 1.0)).rgb;
    }
    fragColor = vec4(sum / 12.0, 1.0);
}
