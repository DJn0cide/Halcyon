// Is a place (from the camera) inside a boat's hull, where no water is (Hulls.java)? The including shader says where the boxes are: HULLS, how many in x, and HULL(i), three rows each.
bool inHull(vec3 p) {
    for (int i = 0; i < int(HULLS.x); i++) {
        vec4 q = vec4(p, 1.0);
        if (all(lessThan(abs(vec3(dot(HULL(3 * i), q), dot(HULL(3 * i + 1), q), dot(HULL(3 * i + 2), q))), vec3(1.0)))) return true;
    }
    return false;
}
