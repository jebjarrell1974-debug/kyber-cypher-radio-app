// Rings leave the centre and carry the song outward. The edge of the screen is a few seconds ago.
void main() {
  vec2 p = centred();
  float r = length(p), s = abs(fract(atan(p.x, p.y) / 6.28318 * 5.0 + uTime * 0.02) * 2.0 - 1.0);
  vec3 c = trail(rot(0.0022 * sin(uTime * 0.21)) * p * (0.968 - 0.010 * uBass)) * 0.984;
  float amp = spec(s * 0.85 + 0.02);
  // A new ring four times a second, so there is dark between them.
  float gate = smoothstep(0.55, 0.95, abs(fract(uTime * 4.0) * 2.0 - 1.0));
  float rad = 0.17 + 0.03 * uBass + 0.16 * amp;
  float ring = smoothstep(0.026, 0.006, abs(r - rad));
  vec3 tint = mix(DEEP, VIOLET, min(1.0, amp * 2.0));
  tint = mix(tint, MAGENTA, smoothstep(0.45, 0.95, amp) * 0.8);
  c = max(c, tint * ring * (0.30 + 1.45 * amp) * (0.25 + 0.75 * gate));
  float core = smoothstep(rad - 0.012, rad - 0.05, r);
  c = mix(c, VOID * 0.4 + VIOLET * 0.22 * uBass, core);
  outColor = vec4(max(c - 0.0016, 0.0), 1.0);
}
