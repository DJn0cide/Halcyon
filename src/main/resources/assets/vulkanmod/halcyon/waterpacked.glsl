// Two values in one half of the shading normal's image (rg16_snorm), which water does not need: how far the small waves turn the normal within a pixel (smallFine), and how high they stand, blocks.
float waterPacked(float fine, float high) { return (floor(clamp(sqrt(fine), 0.0, 1.0) * 255.0 + 0.5) + 256.0 * floor(clamp(high, -1.0, 1.0) * 126.0 + 127.5) - 32639.0) / 32767.0; }
vec2 waterUnpacked(float v) { float i = floor(v * 32767.0 + 32639.5), h = floor(i / 256.0), f = (i - 256.0 * h) / 255.0; return vec2(f * f, (h - 127.0) / 126.0); }
