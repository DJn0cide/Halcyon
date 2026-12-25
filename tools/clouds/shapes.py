"""Makes the table of cloud shapes: src/main/resources/assets/vulkanmod/halcyon/clouds/shape.png (512 x 1024, 16 bit).

To paint it yourself: open the picture in any program that keeps 16 bits (8 work, too). It is 16 x 16 tiles. To the right the air gets more restless (flat decks, heaps, towers), downward the warm layer above
gets stronger. In each tile, to the right the map of clouds is stronger (from between the clouds to their core; the edge of a base is in the middle), upward is up. Red: how dense. Green: how frayed the edge.
Blue: how large the billows. Keep the lowest and the highest row black. Then run the test CloudShapesTest: it checks that rain still has thick cloud above it. Running this script again undoes the painting."""
import struct, zlib, os
S, H, T = 32, 64, 16
def ss(a, b, x):
    t = min(max((x - a) / (b - a), 0.0), 1.0); return t * t * (3 - 2 * t)
def line(pts, x):
    for (a, u), (b, v) in zip(pts, pts[1:]):
        if x <= b: return u + (v - u) * ss(a, b, x)
    return pts[-1][1]
# at which strength it becomes cloud, by height; then the edge's softness; density; fray; billows
def deck(h):  return .49 + .55 * max(0.0, (h - .5) / .5) ** 1.6, .08, .62 + .38 * h, .12 + .2 * ss(.5, 1, h), .07 + .03 * ss(.4, .9, h)
def heap(h):  return .49 + .5 * h ** 1.25, .03, .5 + .5 * h ** .5, .6 + .2 * ss(.05, .5, h), .03 + .15 * ss(.03, .3, h)
COLUMN = [(0, .49), (.07, .5), (.25, .56), (.5, .6), (.72, .66), (.88, .74), (.95, .8), (1, .98)]
NECK = [(0, .49), (.07, .5), (.2, .58), (.45, .62), (.68, .62), (.8, .55), (.87, .41), (.92, .39), (.95, .41), (1, .95)]
# e: up to 0.55 a tower of heads, at 1 a storm whose top has met the ceiling of the weather and spreads
def tower(h, e):
    w = min(max((e - .5) / .5, 0), 1); anvil = ss(.78, .9, h) * w
    return line(COLUMN, h) * (1 - w) + line(NECK, h) * w, .026 + .05 * anvil, (.55 + .45 * h ** .5) * (1 - .5 * anvil), .6 + .2 * ss(.05, .3, h) - .15 * anvil, (.04 + .21 * ss(.02, .15, h)) * (1 - .55 * anvil)
def value(s, h, i, l):
    e = i * (1 - .75 * l); a, b = ss(-.05, .5, e), ss(.35, 1, e)
    d, m, t = deck(h), heap(h), tower(h, e)
    cut, soft, dens, fray, bill = (((x + (y - x) * a) + (z - (x + (y - x) * a)) * b) for x, y, z in zip(d, m, t))
    return ss(0, 1, (s - cut) / soft) * dens * ss(0, .035, h) * (1 - ss(.95, 1, h)), fray, bill / .25
def main():
    rows = []
    tiles = [[[value(x / (S - 1), h / (H - 1), i / (T - 1), l / (T - 1)) for x in range(S)] for h in range(H)] for l in range(T) for i in range(T)]
    for l in range(T):
        for h in reversed(range(H)):
            rows.append(b"\0" + b"".join(struct.pack(">3H", *(round(min(max(v, 0), 1) * 65535) for v in px)) for i in range(T) for px in tiles[l * T + i][h]))
    def chunk(n, d): return struct.pack(">I", len(d)) + n + d + struct.pack(">I", zlib.crc32(n + d))
    p = os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/vulkanmod/halcyon/clouds/shape.png")
    open(p, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", S * T, H * T, 16, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))
    print(os.path.getsize(p), "bytes")
main()
