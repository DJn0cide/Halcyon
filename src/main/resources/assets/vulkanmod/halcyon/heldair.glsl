// Of glowing things in hands (HeldLights.java), at a place in the air from the eye. For the shaders of the near grid.
vec3 heldAt(vec3 v, int held) {
    vec3 sum = vec3(0.0);
    for (int k = 0; k < held; k++) {
        vec3 a = fp.held[2 * k].xyz - v;
        float d2 = dot(a, a), q = d2 / (fp.held[2 * k].w * fp.held[2 * k].w), win = max(1.0 - q * q, 0.0);
        sum += fp.held[2 * k + 1].rgb * (win * win / (d2 + 0.25));
    }
    return sum;
}
