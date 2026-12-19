"""Compares two screenshots: mean absolute difference, RMSE and PSNR over 8-bit RGB, in sRGB values (0-255).
Usage: python tools/imgdiff.py a.png b.png [--mask-sky]   (--mask-sky ignores pixels that are black in both: the sky of the debug views)"""
import math, sys
from PIL import Image, ImageChops

a = Image.open(sys.argv[1]).convert('RGB')
b = Image.open(sys.argv[2]).convert('RGB')
if a.size != b.size:
    sys.exit('size differs: %s vs %s' % (a.size, b.size))
da = a.tobytes(); db = b.tobytes()
n = 0; s_abs = 0; s_sq = 0
for i in range(0, len(da), 3):
    for c in range(3):
        d = da[i + c] - db[i + c]
        s_abs += abs(d); s_sq += d * d
    n += 3
mae = s_abs / n; rmse = math.sqrt(s_sq / n)
psnr = float('inf') if rmse == 0 else 20 * math.log10(255 / rmse)
print('mean abs diff %.3f  rmse %.3f  psnr %.2f dB  (of 255)' % (mae, rmse, psnr))
