#version 330

uniform sampler2D InSampler;

layout(std140) uniform Params {
    vec4 Value;
};

in vec2 texCoord;

out vec4 fragColor;

// Value.x: strength, Value.w: directions sampled (quality)
vec3 bright(vec2 uv) {
    vec3 c = texture(InSampler, clamp(uv, 0.0, 1.0)).rgb;
    return c * smoothstep(0.65, 0.95, dot(c, vec3(0.2126, 0.7152, 0.0722)));
}

void main() {
    vec2 texel = 1.0 / vec2(textureSize(InSampler, 0));
    float scale = float(textureSize(InSampler, 0).y) / 720.0;
    vec3 glow = vec3(0.0);
    int steps = max(int(Value.w), 4);
    for (int i = 0; i < steps; i++) {
        float a = float(i) * 6.2831853 / float(steps);
        vec2 d = vec2(cos(a), sin(a)) * texel * scale;
        glow += bright(texCoord + d * 3.0) * 0.5 + bright(texCoord + d * 8.0) * 0.3 + bright(texCoord + d * 16.0) * 0.2;
    }
    vec3 base = texture(InSampler, texCoord).rgb;
    // screen blend: brightens without clipping to flat white
    vec3 add = clamp(glow / float(steps) * Value.x * 1.5, 0.0, 1.0);
    fragColor = vec4(1.0 - (1.0 - base) * (1.0 - add), 1.0);
}
