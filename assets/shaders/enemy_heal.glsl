~~~section vertex

%include shaders/includes/default_vertex.glsl

~~~section fragment

#ifdef GL_ES
#define LOWP lowp
precision mediump float;
#else
#define LOWP
#endif

in LOWP vec4 v_color;
in vec2 v_texCoords;
in vec4 v_position;
uniform sampler2D u_texture;

out vec4 outColor;

%constArg ca_timeOffset float

%uniform u_perlin512x512
%uniform u_time

vec4 glow(float glow, vec3 origColor) {
    vec3 gold = vec3(0.990, 0.909, 0.319);
    vec3 mixed = origColor + (gold * glow);
    vec4 withAlpha = vec4(mixed, glow);
    return withAlpha;
}

void main() {
    vec3 magenta = vec3(182.0, 109.0, 202.0) / vec3(255.0);
    vec3 blue = vec3(97.0, 255.0, 226.0) / vec3(255.0);

    vec4 baseColor = v_color * texture2D(u_texture, v_texCoords);
    float noiseValue = texture2D(u_perlin512x512, v_texCoords / vec2(3.0)).r;

    float sizeIncrease = 6.0;
    float noiseContrib = 0.3;

    float time = u_time + ca_timeOffset;

    float animTime = mod(time / 1.4, 1.0);

    float glowY = 1.0 - animTime;
    glowY = glowY * sizeIncrease - sizeIncrease / 2;

    float dist = abs(glowY - v_texCoords.y);
    dist += (noiseValue - 0.5) * 0.2;
    dist = min(dist, 1.0);
    float glowStrength = (1.0 - dist);
    glowStrength *= glowStrength * glowStrength * glowStrength;
    glowStrength *= 2.4;
    glowStrength = min(glowStrength, 1.0);
    glowStrength *= 0.9;

    float xDist = abs(0.5 - v_texCoords.x);
    xDist = 1.0 - (xDist * 2.0);
    xDist *= 6.0;
    xDist += (noiseValue - 0.5) * 2.0;
    xDist = min(xDist, 1.0);
    xDist *= xDist;
    glowStrength *= xDist;

    float falloff = v_texCoords.y;
    falloff = falloff;
    falloff *= 3.0;
    falloff = min(falloff, 1.0);
    falloff *= falloff;

    float xMask = texture2D(u_perlin512x512, vec2(v_texCoords.x / 2, 0.0)).r;

    vec3 color = mix(magenta, blue, noiseValue);
    float alpha = glowStrength * falloff * xMask;
    alpha *= 1.4;
    alpha = min(alpha, 1.0);
    outColor = vec4(color, alpha);
}
