#version 330

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(std140) uniform BlurConfig {
    float Keep;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 now = texture(InSampler, texCoord).rgb;
    vec4 prev = texture(PrevSampler, texCoord);
    // a freshly cleared history has alpha 0: do not mix it in (it would darken the first frames)
    float keep = prev.a > 0.5 ? Keep : 0.0;
    // 8-bit targets cannot fade the last few steps, which would leave a permanent faint ghost
    if (all(lessThan(abs(prev.rgb - now), vec3(3.0 / 255.0)))) {
        keep = 0.0;
    }
    fragColor = vec4(mix(now, prev.rgb, keep), 1.0);
}
