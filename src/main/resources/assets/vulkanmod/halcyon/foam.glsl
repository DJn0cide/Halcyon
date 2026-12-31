// Foam on the sea (docs/plans/V2/water.md, "Foam and spray"). wave_map.comp keeps how much of it is left at each point of the water, 0 to 1; that is the share of the place it covers, in a lace
// pattern (foam_lace.comp) whose values are spread evenly: solid when new, then full of holes, then threads.
const float FOAM_LASTS = 4.5;                                    // seconds to a third
const vec4 FOAM_TURN = vec4(0.8, 0.6, -0.6, 0.8);                // of the wider look at the pattern

// From how many standard deviations of its folding on the sea breaks. That is all it takes: how much lies beyond is the same in every sea, so this alone gives the share of the sea that is white,
// about that measured by Monahan and O'Muircheartaigh (1980), 3.84e-6 u^3.41: 1 % at 10 blocks a second, 7 % at 18, 22 % at 25
float foamFrom(float u) { return 4.85 - 1.05 * log(max(u, 1.0)); }
float foamMean(float u) { return min(3.84e-6 * pow(u, 3.41), 0.3) * smoothstep(3.0, 5.0, u); }

#ifdef FOAM_LACE
// How much of a pixel is white. left: of the foam; q: the water's own point there, from the eye; wide: a pixel's width on it. What is too fine to see is just the share
float foamCovers(float left, vec2 q, float wide) {
    float fine = 1.0 - smoothstep(0.04, 0.35, wide), broad = 1.0 - smoothstep(0.3, 1.5, wide);
    if (left < 0.004 || broad <= 0.0) return left;
    const float soft = 0.22;
    float t = min(left, 0.93) * (1.0 + soft), b = textureLod(FOAM_LACE, wp.foamAt.zw + mat2(FOAM_TURN) * q / 43.0, 0.0).r, cover = mix(left, smoothstep(0.0, soft + 0.2 * (1.0 - fine), t - b), broad);
    if (fine > 0.0) {
        float s = 0.5 * (textureLod(FOAM_LACE, wp.foamAt.xy + q / 16.0, 0.0).r + b);
        s = s < 0.5 ? 2.0 * s * s : 1.0 - 2.0 * (1.0 - s) * (1.0 - s);          // the mean of two even values, spread evenly again
        cover = mix(cover, smoothstep(0.0, soft, t - s) * (1.0 - 0.45 * s * s), fine);          // thinner in the middle of its bubbles
    }
    return cover;
}
#endif
