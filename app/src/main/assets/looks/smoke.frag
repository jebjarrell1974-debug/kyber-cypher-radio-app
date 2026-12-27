// Stage smoke. The waveform is the light source and the air pulls it apart.
void main() {
  vec2 p = centred();
  float e = 0.02;
  vec2 f = p * 1.35 + vec2(0.0, -uTime * 0.10);
  float n0 = fbm(f), nx = fbm(f + vec2(e, 0.0)), ny = fbm(f + vec2(0.0, e));
  vec2 curl = vec2(ny - n0, n0 - nx) / e;
  vec2 q = p - curl * (0.0065 + 0.010 * uMid) - vec2(0.0, 0.0075 + 0.007 * uBass);
  vec3 c = trail(q) * vec3(0.984, 0.978, 0.990);
  float asp = uRes.x / min(uRes.x, uRes.y);
  float y = -0.74 * (uRes.y / min(uRes.x, uRes.y)) + 0.34 * wave(p.x / asp * 0.5 + 0.5);
  float line = smoothstep(0.030, 0.0, abs(p.y - y));
  vec3 tint = mix(VIOLET, MAGENTA, 0.5 + 0.5 * sin(uTime * 0.23 + p.x * 1.6));
  c += tint * line * (0.10 + 0.55 * uLevel);
  outColor = vec4(min(max(c - 0.0011, 0.0), 1.6), 1.0);
}
