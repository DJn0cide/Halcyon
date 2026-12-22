#!/usr/bin/env python3
"""How close the denoised picture is to the reference (docs/plans/M5/denoiser.md). One launch, a minute or so.

  python tools/denoise.py <label> [--validate] [--refs <label>] [--samples N] [--fsr] [--heat] [scene ...]

Each scene is photographed without a denoiser, with ours and as the reference (same bounce count, native size). Printed against the reference: PSNR, SSIM,
mean brightness (1 = no light lost), specks (per thousand pixels far darker / far brighter than their place in the reference: black speckles, fireflies) and
worst (mean error of the worst 1% of 16 x 16 blocks: trails, ghosts). `flicker` = mean spread of a pixel over 6 frames in a row (of 255), denoised.
Scenes with shotCommands (a lamp removed, a block mined) are photographed 4, 8 and 20 frames after them, against the settled picture.
--refs takes the references of an earlier label instead of making them again. --fsr: through FSR 4.1 Quality, as played. --heat: error pictures.
"""
import json, math, os, subprocess, sys
from pathlib import Path
from PIL import Image, ImageChops, ImageStat
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import metrics, OUT, ROOT, shots_of

SCENES = ["m4-cost-f", "m46-cave2", "m4-window-day", "m4-move-f", "m4-cost-pond"]
HALL = ["m5-hall-dark", "m5-hall-lava", "m5-hall-pool", "m5-hall-swim", "m5-hall-lamp", "m5-hall-mine"]   # the user's cave pictures, plans/M5/repairs.md
LATE, BURST = (4, 8, 20), 6
FSR = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"


def scene_file(s):
    return json.loads((ROOT / "bench/scenes" / f"{s.split('@')[0]}.json").read_text(encoding="utf-8"))


def luma(p):
    return Image.open(p).convert("L")


def specks(p, ref):
    """Per thousand pixels: less than 0.4 x and more than 2 x the reference's local brightness (5 x 5 mean), where it is not black."""
    from PIL import ImageFilter
    r = luma(ref).filter(ImageFilter.BoxBlur(2))
    a = luma(p)
    dark = ImageChops.subtract(r.point(lambda v: v * 0.4 if v > 16 else 0), a).point(lambda v: 255 if v > 1 else 0)
    light = ImageChops.subtract(a, r.point(lambda v: min(255, v * 2 + 12))).point(lambda v: 255 if v > 1 else 0)
    return [ImageStat.Stat(i).mean[0] / 0.255 for i in (dark, light)]


def worst(p, ref):
    b = ImageChops.difference(Image.open(p).convert("RGB"), Image.open(ref).convert("RGB")).convert("F").reduce(16)
    v = sorted(b.get_flattened_data(), reverse=True)
    n = max(1, len(v) // 100)
    return sum(v[:n]) / n


def flicker(paths):
    """Mean over the picture of a pixel's standard deviation in time."""
    from PIL import ImageMath
    im = {f"i{k}": luma(p).convert("F") for k, p in enumerate(paths)}
    n = len(im)
    sd = ImageMath.lambda_eval(lambda v: (sum(v[k] * v[k] for k in im) / n - (sum(v[k] for k in im) / n) * (sum(v[k] for k in im) / n)), **im)
    return ImageStat.Stat(sd.point(lambda v: v * 1 + 0)).mean[0] ** 0.5


def main():
    args = sys.argv[1:]
    samples, refs = "256", None
    for key in ("--samples", "--refs"):
        if key in args:
            i = args.index(key)
            if key == "--samples": samples = args[i + 1]
            else: refs = args[i + 1]
            del args[i:i + 2]
    validate, fsr, heat = ("--" + k in args for k in ("validate", "fsr", "heat"))
    args = [a for a in args if not a.startswith("--")]
    label, scenes = args[0], [x for a in args[1:] or SCENES for x in (HALL if a == "hall" else [a])]
    up = "@upscaler=fsr4" if fsr else ""
    on, off, ref = up + "@denoiser=halcyon@view=shaded", up + "@denoiser=off@view=shaded", "@view=reference@still=true"
    runs, table = [], []   # (scene, name, picture, compared with)
    pic = lambda s: [(label if not (refs and s.endswith(ref)) else refs, x) for x in shots_of(s)]
    for s in scenes:
        if scene_file(s).get("shotCommands"):
            settled = f"{s}{on}@late=110"
            late = [f"{s}{on}@late={n}" for n in LATE]
            runs += [settled, *late]
            table += [(s, f"+{n}", a, b) for n, l in zip(LATE, late) for a, b in zip(pic(l), pic(settled))]
            continue
        burst = "" if any(scene_file(s).get(k) for k in ("shotMovePerFrame", "shotYawPerFrame", "shotMobMovePerFrame")) else f"@burst={BURST}"
        runs += [s + on + burst] + ([s + off, s + ref] if not refs else [])
        for a, b in zip(pic(s + off), pic(s + ref)): table.append((s, "off", a, b) if not refs else (s, "off", (refs, a[1]), b))
        table += [(s, "on", a, b) for a, b in zip(pic(s + on + burst), pic(s + ref))]
    props = {"halcyonSwayTime": "10", "halcyonRefBounces": "1", "halcyonBenchSamples": samples, "halcyonBenchRecord": "2"}
    if FSR.is_dir(): props["halcyonFsrDir"] = FSR.as_posix()
    env = dict(os.environ, CAPTURE_PROPS=",".join(f"{k}={v}" for k, v in props.items()) + "," + os.environ.get("CAPTURE_PROPS", ""))
    subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *(["--validate"] if validate else []), *runs], cwd=ROOT, env=env)
    path = lambda x: OUT / x[0] / f"{x[1]}.png"
    for s, name, a, b in table:
        a, b = path(a), path(b)
        if not (a.exists() and b.exists()): continue
        m, (dark, light) = metrics(a, b), specks(a, b)
        lost = ImageStat.Stat(luma(a)).mean[0] / max(1e-6, ImageStat.Stat(luma(b)).mean[0])
        more = [a] + [p for p in (a.with_name(f"{a.stem}~{k}.png") for k in range(1, BURST)) if p.exists()]
        still = f"  flicker {flicker(more):.2f}" if len(more) > 1 else ""
        view = a.stem.rsplit("_", 1)[1]
        print(f"{s + ' ' + view:18} {name:4} PSNR {m[2]:6.2f}  SSIM {m[3]:.4f}  light {lost:.3f} ({ImageStat.Stat(luma(b)).mean[0]:.1f})  "
              f"specks {dark:5.1f} dark {light:5.1f} bright  worst {worst(a, b):5.1f}{still}", flush=True)
        if heat: ImageChops.difference(Image.open(a).convert("RGB"), Image.open(b).convert("RGB")).point(lambda v: min(255, v * 4)).save(a.with_name(a.stem + "_error.png"))
    for f in sorted((ROOT / "debug/lighting" / f"cap_{label}").glob("*denoiser=halcyon*.json")):
        d = json.loads(f.read_text(encoding="utf-8"))
        p = d.get("accelLive", {}).get("primary", {})
        if "late=" not in f.stem: print(f"{f.stem.split('@')[0]:18} frame {d['frame']['avg']:6} low1 {d['frame'].get('low1')} shade {p.get('shadeGpuMsPerFrame')} denoise {p.get('denoiseGpuMsPerFrame')} MB {p.get('denoiseMegabytes')} passes {p.get('denoisePassesMs')}")


if __name__ == "__main__":
    main()
