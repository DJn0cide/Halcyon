#!/usr/bin/env python3
"""How a surface looks in the first frames after it came into view (docs/profiler/tests.md): a camera that turns right all the time, judged against the
same pose accumulated, by columns from the right edge. light: brightness against the reference (1 = right), error: mean difference in percent.

  python tools/reveal.py <label> [--refs <label>] [--again] [scene]     default scene cave-berry-turn; half a minute with --refs
"""
import json, math, os, subprocess, sys
from PIL import Image, ImageChops, ImageStat
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import OUT, ROOT

AGES = ((0, 1), (1, 3), (3, 6), (6, 12), (12, 25), (25, 1000))   # frames in view


def main():
    args, refs = sys.argv[1:], None
    again = "--again" in args   # only score the pictures that are there
    if again: args.remove("--again")
    if "--refs" in args:
        i = args.index("--refs"); refs = args[i + 1]; del args[i:i + 2]
    label, scene = args[0], args[1] if len(args) > 1 else "cave-berry-turn"
    on, ref = f"{scene}@upscaler=fsr4@denoiser=halcyon@view=shaded", f"{scene}@view=reference@still=true"
    fsr = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"
    env = dict(os.environ, CAPTURE_PROPS=",".join(x for x in (f"halcyonSwayTime=10,halcyonBenchSamples=2048,halcyonBenchRecord=1,halcyonFsrDir={fsr.as_posix()}", os.environ.get("CAPTURE_PROPS")) if x))
    if not again: subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, on, *([] if refs else [ref])], cwd=ROOT, env=env, stdout=subprocess.DEVNULL)
    find = lambda l, s: Image.open(next((OUT / l).glob(s + "_?.png"))).convert("L")
    a, b = find(label, on), find(refs or label, ref)
    rate = abs(json.loads((ROOT / "bench/scenes" / f"{scene}.json").read_text(encoding="utf-8"))["shotYawPerFrame"])
    half = math.tan(math.radians(35)) * 16 / 9
    column = lambda frames: min(2560, round(1280 * (1 - math.tan(math.atan(half) - math.radians(min(frames * rate, 100))) / half)))   # from the right edge, at mid height
    out = []
    for young, old in AGES:
        lo, hi = column(young), column(old)
        if hi - lo < 4: continue
        name = f"{young}-{old}" if old < 1000 else "older"
        x, y = (p.crop((2560 - hi, 0, 2560 - lo, 1440)) for p in (a, b))
        m = ImageStat.Stat(y).mean[0]
        out.append(f"{name}: light {ImageStat.Stat(x).mean[0] / m:.3f} error {100 * ImageStat.Stat(ImageChops.difference(x, y)).mean[0] / m:4.1f} %")
    print(f"{label:8}", " | ".join(out), flush=True)


if __name__ == "__main__":
    main()
