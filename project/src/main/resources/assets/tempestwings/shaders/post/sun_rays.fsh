#version 330

uniform sampler2D InSampler;

layout(std140) uniform Params {
    vec4 Value;
};

in vec2 texCoord;

out vec4 fragColor;

// Value.xy: sun position on screen, Value.z: strength, Value.w: steps (quality)
void main() {
    int steps = max(int(Value.w), 12);
    vec2 stride = (Value.xy - texCoord) / float(steps);
    float fade = pow(0.93, 24.0 / float(steps)); // same falloff along the ray at every quality
    vec2 uv = texCoord;
    vec3 rays = vec3(0.0);
    float weight = 1.0;
    for (int i = 0; i < steps; i++) {
        uv += stride;
        if (uv.x >= 0.0 && uv.x <= 1.0 && uv.y >= 0.0 && uv.y <= 1.0) {
            vec3 c = texture(InSampler, uv).rgb;
            rays += c * smoothstep(0.75, 0.98, dot(c, vec3(0.2126, 0.7152, 0.0722))) * weight;
        }
        weight *= fade;
    }
    vec3 base = texture(InSampler, texCoord).rgb;
    vec3 add = clamp(rays / (float(steps) * 0.5) * Value.z * vec3(1.0, 0.92, 0.75), 0.0, 1.0);
    fragColor = vec4(1.0 - (1.0 - base) * (1.0 - add), 1.0);
}
