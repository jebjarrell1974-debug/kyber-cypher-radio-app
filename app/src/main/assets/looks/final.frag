// Soft bloom, vignette and a little grain so dark purples don't band.
void main() {
  vec2 t = 1.0 / uRes;
  vec3 c = texture(uPrev, vUv).rgb, g = vec3(0.0);
  for (int i = 0; i < 8; i++) {
    float a = float(i) * 0.7854;
    g += texture(uPrev, vUv + vec2(cos(a), sin(a)) * t * 6.0).rgb;
    g += texture(uPrev, vUv + vec2(cos(a + 0.39), sin(a + 0.39)) * t * 15.0).rgb * 0.7;
  }
  c += g / 13.6 * 0.42;
  c = VOID + c * (1.0 - VOID);
  c = 1.0 - exp(-1.55 * c);
  vec2 v = vUv * 2.0 - 1.0;
  c *= 1.0 - 0.28 * dot(v, v) * 0.5;
  c += (hash(vUv * uRes + fract(uTime) * 61.0) - 0.5) / 190.0;
  outColor = vec4(c, 1.0);
}
