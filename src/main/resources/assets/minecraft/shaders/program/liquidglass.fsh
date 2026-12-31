#version 150

uniform sampler2D DiffuseSampler;
uniform float Radius;
uniform vec2 BlurXY;
uniform vec2 BlurCoord;
uniform float CornerRadius;
uniform float Opacity;
uniform vec2 InSize;

in vec2 texCoord;
out vec4 fragColor;

vec4 blurSample(vec2 uv, vec2 o) {
    vec4 sum = texture(DiffuseSampler, uv) * 0.26;
    sum += texture(DiffuseSampler, uv + vec2(o.x, 0.0)) * 0.10;
    sum += texture(DiffuseSampler, uv - vec2(o.x, 0.0)) * 0.10;
    sum += texture(DiffuseSampler, uv + vec2(0.0, o.y)) * 0.10;
    sum += texture(DiffuseSampler, uv - vec2(0.0, o.y)) * 0.10;

    vec2 d = o * 0.7071;
    sum += texture(DiffuseSampler, uv + vec2(d.x, d.y)) * 0.055;
    sum += texture(DiffuseSampler, uv + vec2(-d.x, d.y)) * 0.055;
    sum += texture(DiffuseSampler, uv + vec2(d.x, -d.y)) * 0.055;
    sum += texture(DiffuseSampler, uv + vec2(-d.x, -d.y)) * 0.055;

    vec2 o2 = o * 1.8;
    sum += texture(DiffuseSampler, uv + vec2(o2.x, 0.0)) * 0.03;
    sum += texture(DiffuseSampler, uv - vec2(o2.x, 0.0)) * 0.03;
    sum += texture(DiffuseSampler, uv + vec2(0.0, o2.y)) * 0.03;
    sum += texture(DiffuseSampler, uv - vec2(0.0, o2.y)) * 0.03;
    return sum;
}

void main() {
    vec4 base = texture(DiffuseSampler, texCoord);
    float radius = clamp(Radius, 0.0, 64.0);
    float opacity = clamp(Opacity, 0.0, 1.0);
    if (opacity <= 0.001 || radius <= 0.0) {
        fragColor = base;
        return;
    }

    vec2 spaceSize = InSize;
    if (BlurXY.x + BlurCoord.x <= InSize.x * 0.5 + 1.0
            && BlurXY.y + BlurCoord.y <= InSize.y * 0.5 + 1.0) {
        spaceSize = InSize * 0.5;
    }
    vec2 p = texCoord * spaceSize;
    vec2 center = BlurXY + BlurCoord * 0.5;
    vec2 halfSize = max(BlurCoord * 0.5, vec2(0.0001));
    float corner = min(CornerRadius, min(halfSize.x, halfSize.y));
    vec2 rel = p - center;
    vec2 q = abs(rel) - (halfSize - vec2(corner));
    float sd = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - corner;
    if (sd > 1.5) {
        fragColor = base;
        return;
    }

    float aa = smoothstep(1.0, -1.0, sd);
    float inside = max(0.0, -sd);
    // p 坐标系为半物理像素，换算为与 p 一致的量纲
    float radiusSpace = radius * 0.5;
    float edgeWidth = max(4.0, min(min(halfSize.x, halfSize.y) * 0.35,
            max(corner * 1.6, radiusSpace * 1.2)));
    float rim = 1.0 - smoothstep(0.0, edgeWidth, inside);

    // 苹果液体玻璃：边缘像厚玻璃一样折射背景
    vec2 dir = normalize(rel + vec2(0.0001));
    float bend = rim * rim * min(radiusSpace * 1.2, min(halfSize.x, halfSize.y) * 0.16);
    vec2 sampleUV = texCoord - dir * (bend / spaceSize);

    vec2 texel = 1.0 / InSize;
    vec2 o = texel * radius;
    vec4 glass = blurSample(sampleUV, o);

    // 轻微提升饱和度和对比度，让透过玻璃的背景更通透
    float luma = dot(glass.rgb, vec3(0.2126, 0.7152, 0.0722));
    glass.rgb = mix(vec3(luma), glass.rgb, 1.32);
    glass.rgb = clamp((glass.rgb - 0.5) * 1.04 + 0.5, 0.0, 1.0);

    // 边缘高光与内阴影，模拟玻璃厚度和透光质感
    vec2 nrm = normalize(rel / max(halfSize, vec2(0.0001)) + vec2(0.0001));
    float light = clamp(dot(nrm, normalize(vec2(-0.7, -0.7))), 0.0, 1.0);
    float rimGlow = pow(rim, 2.4);
    glass.rgb += vec3(0.85, 0.92, 1.0) * rimGlow * (0.10 + 0.30 * light);
    glass.rgb *= 1.0 - 0.10 * rim * (1.0 - light);
    glass.rgb = mix(glass.rgb, glass.rgb * vec3(0.96, 0.98, 1.04), 0.25 * rim);

    fragColor = vec4(mix(base.rgb, clamp(glass.rgb, 0.0, 1.0), aa * opacity), base.a);
}
