"""Reads a white furnace photograph (docs/plans/M3/furnace.md): every pixel should be 127.5 / 255 (radiance 1 x 0.5, no tone map).
usage: python tools/furnace.py shot.png [shot2.png ...]   (run without -I: needs Pillow)"""
import sys
from PIL import Image

def stats(path):
    im = Image.open(path).convert("RGB")
    px = list(im.getdata())
    n = len(px)
    mean = [sum(p[c] for p in px) / n / 127.5 for c in range(3)]
    lum = [(p[0] + p[1] + p[2]) / 3 / 127.5 for p in px]
    lum.sort()
    return mean, lum[int(n * 0.01)], lum[int(n * 0.5)], lum[int(n * 0.99)]

for f in sys.argv[1:]:
    mean, p1, p50, p99 = stats(f)
    print("%s: mean radiance r %.4f g %.4f b %.4f   1%% %.3f  median %.3f  99%% %.3f" % (f, mean[0], mean[1], mean[2], p1, p50, p99))
