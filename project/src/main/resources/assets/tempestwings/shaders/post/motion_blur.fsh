#version 330

uniform sampler2D InSampler;

layout(std140) uniform Params {
    vec4 Value;
};

in vec2 texCoord;

out vec4 fragColor;

// Value.xy: how far the picture moved, in texture coordinates, Value.w: samples (quality)
void main() {
    vec3 sum = vec3(0.0);
    int steps = max(int(Value.w), 6);
    for (int i = 0; i < steps; i++) {
        float t = float(i) / float(steps - 1) - 0.5;
        sum += texture(InSampler, clamp(texCoord + Value.xy * t, 0.0, 1.0)).rgb;
    }
    fragColor = vec4(sum / float(steps), 1.0);
}
