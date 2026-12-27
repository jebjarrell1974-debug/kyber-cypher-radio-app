#version 300 es
precision highp float;
// Shared by every look. Audio comes from the stream that is already playing.
uniform sampler2D uPrev;   // the last frame, for trails
uniform sampler2D uAudio;  // row 0: spectrum low to high, row 1: waveform
uniform vec2 uRes;
uniform float uTime, uBass, uMid, uHigh, uBeat, uLevel;
in vec2 vUv;
out vec4 outColor;

const vec3 VOID   = vec3(0.022, 0.018, 0.045);
const vec3 VIOLET = vec3(0.640, 0.330, 0.965);
const vec3 DEEP   = vec3(0.270, 0.090, 0.780);
const vec3 ORCHID = vec3(0.850, 0.710, 1.000);
const vec3 MAGENTA= vec3(0.910, 0.270, 0.940);
const vec3 TERM   = vec3(0.220, 0.850, 0.480);
const vec3 CYAN   = vec3(0.150, 0.780, 0.900);

float spec(float x) { return texture(uAudio, vec2(clamp(x, 0.004, 0.996), 0.25)).r; }
float wave(float x) { return texture(uAudio, vec2(clamp(x, 0.004, 0.996), 0.75)).r * 2.0 - 1.0; }
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p) {
  vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) { float v = 0.0, a = 0.5; for (int i = 0; i < 4; i++) { v += a * noise(p); p = rot(0.6) * p * 2.03; a *= 0.5; } return v; }
// Centred coordinates, short side runs -1 to 1.
vec2 centred() { return (vUv * 2.0 - 1.0) * uRes / min(uRes.x, uRes.y); }
vec3 trail(vec2 p) { return texture(uPrev, p * min(uRes.x, uRes.y) / uRes * 0.5 + 0.5).rgb; }
