// Cut glass: six mirrored slices of the same moment, folding in on themselves.
void main() {
  vec2 p = centred();
  float r = length(p), a = atan(p.y, p.x) + uTime * 0.05;
  float seg = 6.28318 / 6.0;
  a = abs(mod(a, seg) - seg * 0.5);
  vec2 k = vec2(cos(a), sin(a)) * r;
  vec3 c = trail(rot(0.012 + 0.010 * uMid) * p * (0.985 - 0.012 * uBass)) * 0.955;
  vec2 g = k * 2.1 - vec2(uTime * 0.09, 0.0);
  float v = 0.0;
  for (int i = 0; i < 3; i++) {
    g = abs(g) - vec2(0.62 + 0.10 * uBass, 0.34);
    g = rot(0.72 + 0.12 * sin(uTime * 0.13)) * g * 1.28;
    v += exp(-26.0 * abs(min(g.x, g.y)));
  }
  float m = spec(clamp(r * 0.55, 0.02, 0.98));
  vec3 tint = mix(DEEP, VIOLET, smoothstep(0.0, 0.8, r));
  tint = mix(tint, CYAN, 0.55 * smoothstep(0.45, 0.9, m) );
  c = max(c, tint * v * (0.10 + 0.95 * m));
  c += ORCHID * 0.10 * uBeat * exp(-r * 7.0);
  outColor = vec4(max(c - 0.002, 0.0), 1.0);
}
