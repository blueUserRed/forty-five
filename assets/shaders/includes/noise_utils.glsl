
Defines:
- uvec3 pcg3d(uvec3 v)
- vec3 random3(vec3 c)
- float snoise3(vec3 p)
- vec2 hash(vec2 p)
- float snoise2(in vec2 p)
- float fbms2(vec2 pos, int octaves, float amplitudeFactor, float frequencyFactor)
- float fbms3(vec3 pos, int octaves, float amplitudeFactor, float frequencyFactor)

~~~section export

/* Derived from: https://www.shadertoy.com/view/XsX3zB */
uvec3 pcg3d(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y*v.z; v.y += v.z*v.x; v.z += v.x*v.y;
    v ^= v >> 16u;
    v.x += v.y*v.z; v.y += v.z*v.x; v.z += v.x*v.y;
    return v;
}

/* Derived from: https://www.shadertoy.com/view/XsX3zB */
vec3 random3(vec3 c) {
    uvec3 v = pcg3d(uvec3(ivec3(c)));
    return vec3(v >> 8u)*(1.0/16777216.0) - 0.5;
}

/* Derived from: https://www.shadertoy.com/view/XsX3zB */
float snoise3(vec3 p) {
    const float F3 =  0.3333333;
    const float G3 =  0.1666667;

    vec3 s = floor(p + dot(p, vec3(F3)));
    vec3 x = p - s + dot(s, vec3(G3));

    vec3 e = step(vec3(0.0), x - x.yzx);

    e.z *= 1.0 - e.x*e.y;
    vec3 i1 = e*(1.0 - e.zxy);
    vec3 i2 = 1.0 - e.zxy*(1.0 - e);

    vec3 x1 = x - i1 + G3;
    vec3 x2 = x - i2 + 2.0*G3;
    vec3 x3 = x - 1.0 + 3.0*G3;

    vec4 w, d;

    w.x = dot(x, x);
    w.y = dot(x1, x1);
    w.z = dot(x2, x2);
    w.w = dot(x3, x3);

    w = max(0.5 - w, 0.0);

    d.x = dot(random3(s), x);
    d.y = dot(random3(s + i1), x1);
    d.z = dot(random3(s + i2), x2);
    d.w = dot(random3(s + 1.0), x3);

    w *= w;
    w *= w;
    d *= w;

    return dot(d, vec4(128.0));
}

/* Derived from: https://www.shadertoy.com/view/Msf3WH */
vec2 hash(vec2 p)
{
    p = vec2( dot(p,vec2(127.1,311.7)), dot(p,vec2(269.5,183.3)) );
    return -1.0 + 2.0*fract(sin(p)*43758.5453123);
}

/* Derived from: https://www.shadertoy.com/view/Msf3WH */
float snoise2(in vec2 p)
{
    const float K1 = 0.366025404;
    const float K2 = 0.211324865;

    vec2  i = floor( p + (p.x+p.y)*K1 );
    vec2  a = p - i + (i.x+i.y)*K2;
    float m = step(a.y,a.x);
    vec2  o = vec2(m,1.0-m);
    vec2  b = a - o + K2;
    vec2  c = a - 1.0 + 2.0*K2;
    vec3  h = max( 0.5-vec3(dot(a,a), dot(b,b), dot(c,c) ), 0.0 );
    vec3  n = h*h*h*h*vec3( dot(a,hash(i+0.0)), dot(b,hash(i+o)), dot(c,hash(i+1.0)));
    return dot( n, vec3(70.0) );
}


float fbms2(vec2 pos, int octaves, float amplitudeFactor, float frequencyFactor) {
    float amplitude = 1.0;
    float frequency = 1.0;
    float value = 0.0;
    for (int i = 0; i < octaves; i++) {
        value += snoise2(pos * frequency) * amplitude;
        frequency *= frequencyFactor;
        amplitude *= amplitudeFactor;
    }
    return value;
}

float fbms3(vec3 pos, int octaves, float amplitudeFactor, float frequencyFactor) {
    float amplitude = 1.0;
    float frequency = 1.0;
    float value = 0.0;
    for (int i = 0; i < octaves; i++) {
        value += snoise3(pos * frequency) * amplitude;
        frequency *= frequencyFactor;
        amplitude *= amplitudeFactor;
    }
    return value;
}
