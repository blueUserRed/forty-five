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
    vec3 grey = vec3(152.0, 152.0, 152.0) / vec3(255.0);
    vec4 baseColor = v_color * texture2D(u_texture, v_texCoords);

    vec3 noisePos = vec3(v_texCoords.x, v_texCoords.y, u_time * 0.02);
    noisePos.x -= u_time * 0.07;
    noisePos.y -= u_time * 0.025;
    noisePos.x /= 5.0;
    noisePos *= 2.0;
    float noise = fbms3(noisePos, 3, 1.0 / 2.0, 2.0);

    float noiseInc = 1.6;

    noise += noiseInc;
    noise /= 1.0 + noiseInc;
    noise *= noise;
    outColor = mix(baseColor, vec4(grey, 1.0), noise);
}
