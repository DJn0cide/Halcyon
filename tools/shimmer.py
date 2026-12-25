#!/usr/bin/env python3
"""How restless a picture is while the camera moves: photographs of consecutive frames at full size, each against the mean of the one before and the one
after it (even movement cancels out, a pixel that jumps to and fro does not). Printed per tenth of the picture from the top: mean difference of 255, and
the share of pixels off by more than 8. Needs a scene with shotMovePerFrame; the heat picture (x 8) lies beside the photographs.

  python tools/shimmer.py <label> scene[@key=value] ...       CAPTURE_PROPS as for tools/captures.py;  --read: only read what is there
"""
import glob, os, subprocess, sys
from PIL import Image, ImageChops
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import OUT, ROOT
SHOTS = 9


def main():
    label, scenes = sys.argv[1], [a for a in sys.argv[2:] if a != "--read"]
    runs = [s + "".join(k for k in ("@upscaler=fsr4", "@denoiser=halcyon", "@view=shaded", "@moving=true", f"@burst={SHOTS}") if k.split("=")[0] + "=" not in s) for s in scenes]
    if "--read" not in sys.argv:
        fsr = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"
        env = dict(os.environ, CAPTURE_PROPS=",".join(x for x in (f"halcyonBenchRecord=1,halcyonFsrDir={fsr.as_posix()}", os.environ.get("CAPTURE_PROPS")) if x))
        subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *runs], cwd=ROOT, env=env, stdout=subprocess.DEVNULL)
    for s, r in zip(scenes, runs):
        views = {}           # each on its own: two views mixed measured how different they are (2026-12-25)
        for f in glob.glob(str(OUT / label / (glob.escape(r) + "_*.png"))):
            view, _, n = Path(f).stem[len(r) + 1:].partition("~")
            if "heat" not in view: views.setdefault(view, []).append((int(n or 0), f))
        for view, files in sorted(views.items()) or [("", [])]:
            a = [Image.open(f).convert("L") for _, f in sorted(files)]
            if len(a) < 3: print(label, s, view, "no photographs"); continue
            heat = None
            for before, now, after in zip(a, a[1:], a[2:]):
                d = ImageChops.difference(now, Image.blend(before, after, 0.5))
                heat = d if heat is None else ImageChops.add(heat, d)      # up to 255: seven differences rarely reach it
            w, h = heat.size
            rows = []
            for i in range(10):
                hist = heat.crop((0, h * i // 10, w, h * (i + 1) // 10)).histogram(); n = sum(hist)
                rows.append((sum(v * c for v, c in enumerate(hist)) / n / (len(a) - 2), 100 * sum(hist[8 * (len(a) - 2):]) / n))
            print(f"{label:8} {s + ' ' + view:30} mean " + " ".join(f"{m:5.2f}" for m, _ in rows) + "   over 8: " + " ".join(f"{o:4.1f}%" for _, o in rows), flush=True)
            heat.save(str(OUT / label / (r + "_heat" + view + ".png")))


if __name__ == "__main__":
    main()
