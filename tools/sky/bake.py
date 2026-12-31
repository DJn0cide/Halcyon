#!/usr/bin/env python3
"""Bakes assets/vulkanmod/halcyon/sky/ (docs/plans/M3/astronomy.md): stars.bin, milkyway.jpg, moon.png. Needs numpy and Pillow; the game never runs this.

  python tools/sky/bake.py <folder with NASA's files>

From NASA (free to use, credit in the docs): milkyway_2020_4k.exr and hiptyc_2020_4k.exr (Deep Star Maps 2020, NASA/Goddard Scientific Visualization Studio),
heasarc_bsc5p.tdat.gz (Bright Star Catalogue 5, HEASARC), halpha.fits (SkyView, survey "H-alpha Comp", CAR, 3600 x 1800, J2000). The moon: photograph and normal map by DJn0cide.
Map units: 1 = 2.7e-3 cd/m2 (from the dark sky away from the Milky Way, 4e-5 cd/m2 of starlight).
"""
import gzip, re, struct, sys, zlib
from pathlib import Path
import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
OUT = HERE.parent.parent / "src/main/resources/assets/vulkanmod/halcyon/sky"
UNIT = 2.7e-3
W, H = 4096, 2048
LUM = np.array([.2126, .7152, .0722])


def exr(path):
    """Half float RGB, ZIP compression, 4096 x 2048: what these files are."""
    b = path.read_bytes(); p = 8
    while b[p]:
        p = b.index(0, b.index(0, p) + 1) + 1
        p += 4 + struct.unpack("<i", b[p:p + 4])[0]
    p += 1
    out = np.empty((H, 3, W), np.float32)
    for o in struct.unpack(f"<{H // 16}Q", b[p:p + 8 * (H // 16)]):
        y, size = struct.unpack("<ii", b[o:o + 8]); d = b[o + 8:o + 8 + size]
        if size < 16 * 3 * W * 2:
            a = np.frombuffer(zlib.decompress(d), np.uint8).astype(np.int64); a[1:] -= 128
            a = np.cumsum(a).astype(np.uint8); h = (len(a) + 1) // 2
            r = np.empty_like(a); r[0::2] = a[:h]; r[1::2] = a[h:]; d = r.tobytes()
        out[y:y + 16] = np.frombuffer(d, "<f2").reshape(16, 3, W)
    return out[:, ::-1, :].transpose(0, 2, 1)


def stars(path):
    text = gzip.open(path, "rt", encoding="latin1").read()
    names = re.search(r"^line\[1\] = (.*)$", text, re.M).group(1).split()
    i = {n: names.index(n) for n in ("ra", "dec", "vmag", "bv_color")}
    rows = []
    for l in text.split("<DATA>\n")[1].splitlines():
        c = l.split("|")
        if len(c) < len(names) or not c[i["vmag"]]: continue       # 14 entries are novae and clusters without a brightness
        rows.append([float(c[i[k]] or .6) for k in ("ra", "dec", "vmag", "bv_color")])
    return np.array(rows, np.float32)


def main():
    src = Path(sys.argv[1]); OUT.mkdir(parents=True, exist_ok=True)
    s = stars(src / "bsc5p.tdat.gz")
    s = s[np.argsort(s[:, 2])]
    (OUT / "stars.bin").write_bytes(s.astype(">f4").tobytes())
    print(len(s), "stars, brightest", s[:4].tolist())

    sky, field = exr(src / "milky4k.exr"), exr(src / "hiptyc4k.exr")
    x, y = ((.5 - s[:, 0] / 360) % 1 * W).astype(int), ((90 - s[:, 1]) / 180 * H).astype(int)
    # the field's scale: stars of magnitude 5 to 6 must sum up to their real light (2.54e-6 lux at magnitude 0)
    lum, area, k = field @ LUM, (2 * np.pi / W) ** 2, []
    for a, b, d, m in zip(x, y, s[:, 1], s[:, 2]):
        if 5 < m < 6 and abs(d) < 60:
            v = lum[max(b - 2, 0):b + 3, max(a - 2, 0):a + 3].sum() * area * np.cos(np.radians(d))
            if v > 0: k.append(2.54e-6 * 10 ** (-.4 * m) / v)
    scale = np.median(k) / UNIT
    print("field scale", scale, "from", len(k), "spread", np.percentile(k, [10, 90]) / np.median(k))
    # the catalogue's stars are drawn as points: out of the map
    for a, b, d, m in zip(x, y, s[:, 1], s[:, 2]):
        r = 2 + int(max(0, 5 - m)); rx = min(int(r / max(np.cos(np.radians(d)), .02)) + 1, W // 2)
        for j in range(max(b - r, 0), min(b + r + 1, H)): field[j, np.arange(a - rx, a + rx + 1) % W] = 0
    sky = sky + np.minimum(field * scale, 3)

    from io import BytesIO
    raw = (src / "halpha.fits").read_bytes(); e = 2880
    while b"END     " not in raw[e - 2880:e]: e += 2880
    ha = np.frombuffer(raw[e:e + 3600 * 1800 * 4], ">f4").reshape(1800, 3600)[::-1].astype(np.float32)
    ha = np.asarray(Image.fromarray(ha).resize((W, H), Image.BICUBIC))
    # Glowing gas: far too faint for the eye (250 R are 3e-6 cd/m2), shown some fifty times brighter, as photographs show it
    gas = np.minimum(.08 * (np.maximum(ha - 3, 0) / 100) ** .75, .8)
    sky += gas[..., None] * np.array([1.0, .22, .32])

    # Andromeda and the Triangulum galaxy are not in the star maps: right ascension, declination, half light radii, position angle, brightness in the middle, colour
    dec, ra = np.radians(90 - (np.arange(H) + .5) * 180 / H)[:, None], np.radians((.5 - (np.arange(W) + .5) / W) * 360)[None]
    for r0, d0, major, minor, angle, bright, col in ((10.685, 41.269, .55, .17, 35, .5, (1, .87, .72)), (23.46, 30.66, .28, .17, 23, .09, (.85, .92, 1))):
        r0, d0, t = np.radians(r0), np.radians(d0), np.radians(angle)
        east = np.degrees(np.cos(dec) * np.sin(ra - r0)); north = np.degrees(np.sin(dec) * np.cos(d0) - np.cos(dec) * np.sin(d0) * np.cos(ra - r0))
        front = np.cos(dec) * np.cos(ra - r0) * np.cos(d0) + np.sin(dec) * np.sin(d0) > 0
        q = np.hypot((north * np.cos(t) + east * np.sin(t)) / major, (east * np.cos(t) - north * np.sin(t)) / minor)
        sky += (front * bright * (.55 * np.exp(-1.68 * q) + .45 * np.exp(-9 * q)))[..., None] * np.array(col)

    print("map", np.percentile(sky @ LUM, [1, 50, 95, 99, 99.9]))
    t = np.clip(sky / 2, 0, 1) ** (1 / 3)           # celestial.glsl: 2 t^3
    Image.fromarray((t * 255 + .5).astype(np.uint8)).save(OUT / "milkyway.jpg", quality=90, subsampling=0)

    # The moon, turned so that its north is up (the picture has it 45 degrees to the left), beside its normal map
    moon, bumps = (Image.open(HERE / n).convert("RGBA") for n in ("moon.webp", "moon_normal.webp"))
    box = moon.getchannel("A").point(lambda v: 255 * (v > 127)).getbbox(); print("moon", box)
    n = 512
    def square(im): return im.crop(box).resize((2 * n, 2 * n), Image.LANCZOS).rotate(-45, Image.BICUBIC).resize((n, n), Image.LANCZOS)
    c = (np.asarray(square(moon)).astype(np.float32) / 255); lin = c[..., :3] ** 2.2
    v = np.asarray(square(bumps)).astype(np.float32) / 255 * 2 - 1
    gx, gy = np.meshgrid((np.arange(n) + .5) / n * 2 - 1, 1 - (np.arange(n) + .5) / n * 2)
    r = np.hypot(gx, gy)
    lin /= (lin @ LUM)[r < .97].mean() * 2.6        # mean 1 / 2.6: celestial.glsl multiplies by 2.6
    lin[r > .985] = lin[(r > .95) & (r < .985)].mean(0)
    cs = np.cos(np.radians(45)); nx, ny = v[..., 0], v[..., 1]
    nx, ny = nx * cs + ny * cs, ny * cs - nx * cs            # the directions turn with the picture (45 degrees to the right)
    keep = np.clip((.95 - r) / .05, 0, 1)                    # the rim of the normal map is the picture's edge, not the moon's shape
    nm = np.stack([nx * keep, ny * keep, np.zeros_like(nx)], -1) * .5 + .5
    both = np.concatenate([np.clip(lin, 0, 1) ** (1 / 2.2), nm], 1)
    Image.fromarray((both * 255 + .5).astype(np.uint8)).save(OUT / "moon.png", optimize=True)


main()
