#!/usr/bin/env python3
"""Bright spots of the radiance cache while flying (docs/profiler/tests.md): the picture at the end of a flight against the same pose accumulated.
Both are blurred to about a block (24 px), so what counts is patches, not grain. spots: share of the picture more than 1.4 x too bright (and by more than
4 of 255), holes: the same too dark, error: mean difference in percent of the reference's light.

  python -W ignore tools/spots.py <label> [--refs <label>] [scene[@key=value] ...]     default cave-dark-fly cave-berry-fly
"""
import glob, os, subprocess, sys
from PIL import Image, ImageChops, ImageFilter, ImageStat
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import OUT, ROOT


def main():
    args, refs = sys.argv[1:], None
    if "--refs" in args:
        i = args.index("--refs"); refs = args[i + 1]; del args[i:i + 2]
    label, scenes = args[0], args[1:] or ["cave-dark-fly", "cave-berry-fly"]
    on = [f"{s}@upscaler=fsr4@denoiser=halcyon@view=shaded" for s in scenes]
    ref = {s: f"{s.split('@')[0]}@view=reference@still=true" for s in scenes}
    fsr = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"
    env = dict(os.environ, CAPTURE_PROPS=",".join(x for x in (f"halcyonSwayTime=10,halcyonBenchSamples=1024,halcyonRefBounces=6,halcyonExposure=2,halcyonBenchRecord=1,halcyonFsrDir={fsr.as_posix()}", os.environ.get("CAPTURE_PROPS")) if x))
    subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *on, *([] if refs else dict.fromkeys(ref.values()))], cwd=ROOT, env=env, stdout=subprocess.DEVNULL)
    find = lambda l, s: Image.open(glob.glob(str(OUT / l / (glob.escape(s) + "_?.png")))[0]).convert("L").filter(ImageFilter.GaussianBlur(24)).resize((640, 360))
    for s, o in zip(scenes, on):
        a, b = find(label, o), find(refs or label, ref[s])
        pairs = list(zip(a.getdata(), b.getdata())); n = len(pairs) / 100
        spots, holes = sum(x > 1.4 * y and x > y + 4 for x, y in pairs) / n, sum(y > 1.4 * x and y > x + 4 for x, y in pairs) / n
        m = ImageStat.Stat(b).mean[0]
        print(f"{label:8} {s:28} spots {spots:5.2f} %  holes {holes:5.2f} %  error {100 * ImageStat.Stat(ImageChops.difference(a, b)).mean[0] / m:5.1f} %  light {ImageStat.Stat(a).mean[0] / m:.3f}", flush=True)


if __name__ == "__main__":
    main()
