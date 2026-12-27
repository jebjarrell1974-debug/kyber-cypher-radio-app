// Load-in corridor after hours. Bass pushes you down it.
void main() {
  vec2 p = centred();
  p += 0.12 * vec2(sin(uTime * 0.31), cos(uTime * 0.23));
  p = rot(0.10 * sin(uTime * 0.17)) * p;
  float r = pow(pow(abs(p.x), 6.0) + pow(abs(p.y) * 0.56, 6.0), 1.0 / 6.0) + 1e-3;
  float z = 0.55 / r;
  float run = z * 3.0 + uTime * 1.5;
  float cell = floor(run), fr = abs(fract(run) - 0.5);
  float s = spec(hash(vec2(cell, 9.0)) * 0.62 + 0.03);
  float fog = exp(-z * 0.26);
  float aa = 0.02 + 0.05 * min(z * 0.3, 1.0);
  float edge = smoothstep(0.05 + aa, 0.05, fr), halo = exp(-fr * 9.0);
  // Lamps along the walls: which side burns depends on the note.
  float side = abs(p.x) > abs(p.y) * 0.56 ? sign(p.x) : 2.0 * sign(p.y);
  float lit = 0.35 + 0.65 * step(0.45, hash(vec2(cell, side)));
  vec3 tint = mix(VIOLET, MAGENTA, hash(vec2(cell, 3.0)) * 0.85);
  tint = mix(tint, CYAN, step(0.86, hash(vec2(cell, 5.0))));
  float e = 0.12 + 1.5 * s + 0.35 * uBeat;
  vec3 c = tint * lit * e * (edge * 1.1 + halo * 0.20) * fog;
  float along = abs(p.x) > abs(p.y) * 0.56 ? p.y * 0.56 / abs(p.x) : p.x / (abs(p.y) * 0.56);
  float rib = smoothstep(0.05, 0.0, abs(fract(along * 2.0 + 0.5) - 0.5) - 0.006);
  c += DEEP * rib * (0.18 + 0.5 * uBass) * fog;
  c = max(c, trail(centred() * 0.978) * 0.84);
  outColor = vec4(c, 1.0);
}
