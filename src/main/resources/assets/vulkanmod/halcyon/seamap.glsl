// Looks at the map of the sea (wave_map.comp). The including shader declares seaMap and wp, the waves' numbers (waves.glsl), first.
// p: from the eye. x height over the flat level, yz slope, w how much the surface folds over there (1 not at all, below 0: it breaks)
vec4 seaAt(vec2 p) {
    float r = max(abs(p.x), abs(p.y)), half_ = 0.0;
    int c = 0;
    for (; c < SEA_SQUARES; c++) { half_ = 0.5 / wp.square[c].w - max(10.0, 3.0 * wp.square[c].z); if (r < half_) break; }
    if (c == SEA_SQUARES) return vec4(0.0, 0.0, 0.0, 1.0);
    vec4 v = textureLod(seaMap, vec3((p + wp.square[c].xy) * wp.square[c].w, (float(c) + 0.5) / float(SEA_SQUARES)), 0.0);
    float next = smoothstep(0.8 * half_, half_, r);
    if (next > 0.0) v = mix(v, c + 1 < SEA_SQUARES ? textureLod(seaMap, vec3((p + wp.square[c + 1].xy) * wp.square[c + 1].w, (float(c) + 1.5) / float(SEA_SQUARES)), 0.0) : vec4(0.0, 0.0, 0.0, 1.0), next);
    return v;
}
vec3 seaNormal(vec4 s) { return normalize(vec3(-s.y, 1.0, -s.z)); }
