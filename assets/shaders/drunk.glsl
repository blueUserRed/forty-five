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

%uniform u_time

%include shaders/includes/noise_utils.glsl

void main() {
    vec2 noisePos = v_texCoords;
    noisePos.x *= 16.0 / 9.0;
    noisePos *= 2.0;
    float noiseX = snoise3(vec3(noisePos, u_time * 0.1));
    float noiseY = snoise3(vec3(noisePos, u_time * 0.1) + vec3(400.0));

    vec2 samplePos = vec2(noiseX, noiseY) - vec2(0.5);

    float xDist = 1.0 - min(1.0 - v_texCoords.x, v_texCoords.x);
    xDist *= xDist * xDist * xDist * xDist * xDist * xDist;
    float yDist = 1.0 - min(1.0 - v_texCoords.y, v_texCoords.y);
    yDist *= yDist * yDist * yDist * yDist * yDist * yDist;

    samplePos *= 0.026 * (1.0 - xDist) * (1.0 - yDist);

//    outColor = vec4(samplePos * (1.0 / 0.025) + vec2(0.5), 0.0, 1.0);

    vec4 color = texture2D(u_texture, v_texCoords + samplePos);
    outColor = v_color * color;
}
