// Shadows of the land in the air (HazeSun.java, far_sun.comp), for the haze and the clouds. The including shader has farparams.glsl and declares hazeSun.
// How much of the light the table was made for reaches a place: p from the eye along the flat map, y its height above the sea.
float shadowed(vec2 p, float y) {
    float seen = 1.0;
    for (int i = 1; i >= 0; i--) {             // the near square lies over the wide one, both fade out at their edge
        vec4 q = fp.hazeSun[i];
        vec2 uv = (p + q.xy) * q.z, off = abs(uv - 0.5) * 2.0;
        float here = 1.0 - smoothstep(0.88, 0.98, max(off.x, off.y));
        if (here <= 0.0) continue;
        vec2 h = textureLod(hazeSun, vec2((clamp(uv.x, 0.002, 0.998) + float(i)) * 0.5, uv.y), 0.0).xy;
        seen = mix(seen, smoothstep(0.0, 1.0, (y - q.w - h.y) / max(h.x - h.y, 0.5)), here);
    }
    return seen;
}
