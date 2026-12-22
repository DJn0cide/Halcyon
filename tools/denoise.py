#!/usr/bin/env python3
"""How close the denoised picture is to the reference (docs/plans/M5/denoiser.md). One launch, a minute or so.

  python tools/denoise.py <label> [--validate] [--refs <label>] [--samples N] [scene ...]

Each scene is photographed without a denoiser, with ours and as the reference (same bounce count, native size), and the error against the reference is
printed: PSNR, SSIM and the mean brightness ratio (1 = no light lost). --refs takes the references of an earlier label instead of making them again.
"""
import os, subprocess, sys
from pathlib import Path
from PIL import Image, ImageStat
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import metrics, OUT, ROOT, shots_of

SCENES = ["m4-cost-f", "m46-cave2", "m4-window-day", "m4-move-f", "m4-cost-pond"]
VARIANTS = {"off": "@denoiser=off@view=shaded", "on": "@denoiser=halcyon@view=shaded"}


def main():
    args = sys.argv[1:]
    samples, refs = "256", None
    for key in ("--samples", "--refs"):
        if key in args:
            i = args.index(key)
            if key == "--samples": samples = args[i + 1]
            else: refs = args[i + 1]
            del args[i:i + 2]
    validate = "--validate" in args
    args = [a for a in args if a != "--validate"]
    label, scenes = args[0], args[1:] or SCENES
    runs = [s + v for s in scenes for v in (VARIANTS.values() if not refs else [VARIANTS["on"]])]
    ref_of = {s: s + "@view=reference@still=true" for s in scenes}
    if not refs: runs += ref_of.values()
    props = {"halcyonSwayTime": "10", "halcyonRefBounces": "1", "halcyonBenchSamples": samples, "halcyonBenchRecord": "1"}
    env = dict(os.environ, CAPTURE_PROPS=",".join(f"{k}={v}" for k, v in props.items()) + "," + os.environ.get("CAPTURE_PROPS", ""))
    subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *(["--validate"] if validate else []), *runs], cwd=ROOT, env=env)
    for s in scenes:
        for r in shots_of(ref_of[s]):
            view = r.rsplit("_", 1)[1]
            ref = OUT / (refs or label) / f"{r}.png"
            for name, v in VARIANTS.items():
                p = OUT / label / f"{s}{v}_{view}.png"
                if not p.exists(): p = OUT / (refs or label) / p.name
                if not (p.exists() and ref.exists()): continue
                m = metrics(p, ref)
                light = ImageStat.Stat(Image.open(p).convert("L")).mean[0] / max(1e-6, ImageStat.Stat(Image.open(ref).convert("L")).mean[0])
                print(f"{s + ' ' + view:22} {name:4} PSNR {m[2]:6.2f}  SSIM {m[3]:.4f}  light {light:.3f}", flush=True)


if __name__ == "__main__":
    main()
