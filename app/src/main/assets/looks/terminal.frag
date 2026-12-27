// The lab at 3 AM. Columns of signal fall and the spectrum decides which ones burn.
void main() {
  vec2 px = vUv * uRes;
  float cw = uRes.x / 26.0;
  vec2 cell = floor(vec2(px.x / cw, px.y / (cw * 1.35)));
  vec2 f = fract(vec2(px.x / cw, px.y / (cw * 1.35)));
  float col = cell.x / 26.0;
  float k = abs(col * 2.0 - 1.0);
  float amp = spec(k * 0.8 + 0.03);
  float rows = uRes.y / (cw * 1.35);
  float sp = 5.0 + 9.0 * hash(vec2(cell.x, 1.0));
  float head = mod(-uTime * sp + hash(vec2(cell.x, 7.0)) * 97.0, rows * 1.25);
  float dist = cell.y - head;
  float tail = dist >= 0.0 ? exp(-dist * 0.17) : 0.0;
  float tick = floor(uTime * (3.0 + 5.0 * hash(cell)));
  // Glyphs are 3 by 5 bit blocks, made up on the spot.
  vec2 g = floor(vec2(f.x * 4.0, f.y * 6.0));
  float on = (g.x < 3.0 && g.y < 5.0) ? step(0.48, hash(cell * 1.7 + g * 7.3 + tick)) : 0.0;
  vec3 tint = mix(TERM * 0.75, VIOLET, smoothstep(0.35, 0.85, amp));
  vec3 c = tint * on * tail * (0.30 + 1.6 * amp);
  if (dist >= 0.0 && dist < 1.0) c += ORCHID * on * (0.35 + 0.6 * amp);
  vec3 old = texture(uPrev, vUv).rgb;
  outColor = vec4(max(c, old * 0.80 - 0.002), 1.0);
}
