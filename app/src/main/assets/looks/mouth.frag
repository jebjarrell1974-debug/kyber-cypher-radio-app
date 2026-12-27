// The mouth from the mask: tall in the middle, tight at the corners, breathing out light.
void main() {
  vec2 p = centred();
  float asp = uRes.x / min(uRes.x, uRes.y);
  // Older light drifts up and down away from the lips and cools off.
  vec2 q = p; q.y *= 0.972 - 0.018 * uBass; q.x *= 0.996;
  q.x += 0.006 * sin(p.y * 5.0 + uTime * 0.7);
  vec3 c = trail(q) * vec3(0.925, 0.905, 0.955);

  float n = 37.0;
  float u = (p.x / asp) * 0.5 + 0.5;
  float id = floor(u * n);
  float x = (id + 0.5) / n, k = abs(x * 2.0 - 1.0);
  float env = pow(max(0.0, cos(k * 1.5708)), 0.75);
  float h = env * (0.05 + 0.95 * spec(k * 0.8 + 0.02)) * 0.92 + 0.012;
  float w = asp / n;
  vec2 b = vec2(p.x - (x * 2.0 - 1.0) * asp, p.y);
  float d = length(max(abs(b) - vec2(w * 0.34, h), 0.0));
  float bar = smoothstep(0.012, 0.0, d);
  vec3 tint = mix(VIOLET, ORCHID, smoothstep(0.25, 0.0, abs(p.y)) * (0.35 + 0.5 * uBeat));
  c = max(c, tint * bar);
  c += DEEP * 0.05 * exp(-abs(d) * 9.0) * (0.3 + uLevel);
  outColor = vec4(max(c - 0.0025, 0.0), 1.0);
}
