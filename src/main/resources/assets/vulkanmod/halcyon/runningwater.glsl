// Water that runs (docs/plans/V2/water.md, "Running water"): on slopes and down the sides of falls. The same small waves as on a lake, but carried along by the water. After smallwaves.glsl.
// N: the smooth normal there, p: from the eye, d: the ray, wide: a pixel across it. xyz: what to add to N, w: the variance of the slopes no pixel shows.
const float RUN_TURN = 1.5, FALL_PACE = 3.0;      // seconds the waves of a slope are carried before they begin again, blocks a second down a fall

// Both halves of a tile: slopes along v, as far as pixels show them
vec2 runTile(int i, vec2 v, float long_, inout float over) {
    const float shortest[2] = float[](0.17, 0.75);
    vec2 shown = 1.0 - smoothstep(vec2(0.2), vec2(0.75), long_ / (shortest[i] * vec2(1.0, 2.1)));
    over += dot(vec2(0.5), 1.0 - shown * shown);
    if (shown.y <= 0.0) return vec2(0.0);
    vec4 g = smallTileAt(i, v);
    return g.xy * shown.x + g.zw * shown.y;
}
vec4 runsAt(vec3 p, vec3 N, vec3 d, float wide) {
    float tilt = sqrt(max(1.0 - N.y * N.y, 0.0)), run = smoothstep(0.01, 0.12, tilt), over = 0.0;
    if (run <= 0.0) return vec4(0.0);
    float long_ = wide / max(abs(dot(N, d)), 0.05), seconds = wp.limitAt[1].w, top = smoothstep(0.4, 0.75, abs(N.y)), much = 0.0;
    vec3 sum = vec3(0.0);
    if (top > 0.0) {
        // Which way is down changes from block to block, so waves carried on for long would be torn apart: they are carried for a moment, in two layers that take turns while the other one starts again
        vec2 down = N.xz * sign(N.y) / tilt * min(0.6 + 5.0 * tilt, 3.0);
        vec2 slow = wp.smallAt[2].xy + p.xz * wp.smallAt[2].z;
        float turn = seconds / RUN_TURN + 0.25 * (sin(6.2831853 * 7.0 * slow.x) + sin(6.2831853 * 5.0 * slow.y + 1.0));         // not all at once
        vec2 g = vec2(0.0);
        float a = 0.03 + 0.08 * min(2.0 * tilt, 1.0), w0 = abs(2.0 * fract(turn) - 1.0), o = 0.0;
        for (int k = 0; k < 2; k++) {
            float at = turn + 0.5 * float(k), w = k == 0 ? 1.0 - w0 : w0;
            vec2 q = p.xz - down * ((fract(at) - 0.5) * RUN_TURN);
            for (int i = 0; i < 2; i++) g += w * runTile(i, wp.smallAt[i].xy + q * wp.smallAt[i].z + 0.37 * float(k), long_, o);
        }
        sum.xz -= g * (a * top / length(vec2(w0, 1.0 - w0)) * 0.7);
        over += 0.25 * o * a * a * top;
        much += top * a * a;
    }
    if (top < 1.0) {
        // Down a wall everything falls alike; the waves are drawn out along the way
        const float DRAWN = 0.3;
        float a = 0.13 * (1.0 - top), y = (wp.shelterAt.w + p.y + FALL_PACE * seconds) * DRAWN, o = 0.0;
        vec2 share = N.xz * N.xz;
        share *= share;
        share /= max(share.x + share.y, 1e-6);
        for (int i = 0; i < 2; i++) {
            float z = wp.smallAt[i].z;
            if (share.x > 0.02) { vec2 g = runTile(i, vec2(wp.smallAt[i].y + p.z * z, y * z), long_, o); sum -= vec3(0.0, g.y * DRAWN, g.x) * (a * 0.7 * share.x); }
            if (share.y > 0.02) { vec2 g = runTile(i, vec2(wp.smallAt[i].x + p.x * z, y * z), long_, o); sum -= vec3(g.x, g.y * DRAWN, 0.0) * (a * 0.7 * share.y); }
        }
        over += 0.25 * o * a * a;
        much += a * a;
    }
    return vec4(sum * run, over * run * run);
}
