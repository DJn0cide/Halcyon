#!/usr/bin/env python3
"""Which surfaces flicker, sparkle or stray from the reference (docs/profiler/tests.md): water, solid faces by how flat they are seen, plants, the rest.

  python tools/surfaces.py <label> [--refs <label>] [--samples N] [--native (no FSR, so no jitter)] scene     about a minute; the reference is made once and taken again with --refs

swing: how far a pixel's brightness moves over 40 frames, camera and plants still; flicker: share of pixels that move by more than 10 of 255.
dots: share of pixels brighter than 1.4 x the brightest reference pixel within 2 pixels, still / with the plants waving (scene setting wind=1, which ends in
the reference's pose). error: mean difference from the reference in percent of its brightness, still / waving.
"""
import json, math, os, subprocess, sys
from pathlib import Path
from PIL import Image, ImageChops, ImageFilter
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import OUT, ROOT

W, H = 1280, 720
NAMES = ("water", "plants", "flat, n.v < 0.1", "flat, n.v < 0.25", "rest")
ON = "@upscaler=fsr4@denoiser=halcyon"
FSR = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"


def classes(flags, normal, yaw, pitch, fov=70.0):
    f, yaw, pitch = math.tan(math.radians(fov / 2)), math.radians(yaw), math.radians(pitch)
    ahead = (-math.sin(yaw) * math.cos(pitch), -math.sin(pitch), math.cos(yaw) * math.cos(pitch))
    right = (-math.cos(yaw), 0.0, -math.sin(yaw))
    up = (-math.sin(yaw) * math.sin(pitch), math.cos(pitch), math.cos(yaw) * math.sin(pitch))
    fl, nn, out = flags.tobytes(), normal.tobytes(), bytearray(W * H)
    for i in range(W * H):
        if fl[3 * i] > 20: out[i] = 1; continue
        if fl[3 * i + 2] > 20: continue
        n = [nn[3 * i + a] / 127.5 - 1 for a in range(3)]
        u, v = ((i % W + 0.5) / W * 2 - 1) * f * W / H, (1 - (i // W + 0.5) / H * 2) * f
        d = [ahead[a] + u * right[a] + v * up[a] for a in range(3)]
        nv = abs(sum(a * b for a, b in zip(n, d))) / math.sqrt(sum(a * a for a in d) * max(1e-6, sum(a * a for a in n)))
        out[i] = 2 if nv < 0.1 else 3 if nv < 0.25 else 4
    return bytes(out)


def main():
    global ON
    args, refs, samples = sys.argv[1:], None, "4096"
    if "--native" in args: args.remove("--native"); ON = ON.replace("fsr4", "off")
    for key in ("--refs", "--samples"):
        if key in args:
            i = args.index(key)
            if key == "--refs": refs = args[i + 1]
            else: samples = args[i + 1]
            del args[i:i + 2]
    label, scene = args
    ref = f"{scene}@view=reference@still=true"
    runs = [f"{scene}{ON}@view=shaded@burst=40", f"{scene}{ON}@view=shaded@wind=1"] + ([] if refs else [ref, scene + "@view=flags", scene + "@view=normal"])
    props = {"halcyonSwayTime": "10", "halcyonBenchSamples": samples, "halcyonBenchRecord": "1"}
    if FSR.is_dir(): props["halcyonFsrDir"] = FSR.as_posix()
    env = dict(os.environ, CAPTURE_PROPS=",".join([f"{k}={v}" for k, v in props.items()] + [x for x in [os.environ.get("CAPTURE_PROPS")] if x]))
    subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *runs], cwd=ROOT, env=env, stdout=subprocess.DEVNULL)
    view = json.loads((ROOT / "bench/scenes" / f"{scene}.json").read_text(encoding="utf-8"))["views"][0]
    at = lambda l, s, more="": OUT / l / f"{s}_{view['name']}{more}.png"
    small = lambda im: im.resize((W, H), Image.BOX)
    guide = lambda s: Image.open(at(refs or label, scene + "@view=" + s)).convert("RGB").resize((W, H), 0)
    cls = classes(guide("flags"), guide("normal"), view["yaw"], view["pitch"])
    truth = Image.open(at(refs or label, ref)).convert("L")
    top = truth.filter(ImageFilter.MedianFilter(3)).filter(ImageFilter.MaxFilter(5)).point(lambda x: min(255, int(x * 1.4 + 6)))
    fine = small(truth).tobytes()
    dots, errors = [], []
    for run in runs[:2]:
        im = Image.open(at(label, run)).convert("L")
        dots.append(ImageChops.subtract(im, top).point(lambda v: 255 if v else 0).filter(ImageFilter.MaxFilter(3)).resize((W, H), 0).tobytes())
        errors.append(ImageChops.difference(small(im), small(truth)).tobytes())
    lo = hi = None
    for k in range(40):
        p = at(label, runs[0], f"~{k}" if k else "")
        if not p.exists(): continue
        im = small(Image.open(p).convert("L"))
        lo, hi = (im, im) if lo is None else (ImageChops.darker(lo, im), ImageChops.lighter(hi, im))
    swing = ImageChops.subtract(hi, lo).tobytes()
    Image.frombytes("L", (W, H), swing).point(lambda v: min(255, v * 8)).save(OUT / label / f"{scene}_swing.png")
    for c, name in enumerate(NAMES):
        ix = [i for i in range(W * H) if cls[i] == c]
        n, light = max(1, len(ix)), max(1, sum(fine[i] for i in ix))
        print(f"{label:8} {name:17} area {100 * n / W / H:5.1f} %  swing {sum(swing[i] for i in ix) / n:5.2f}  flicker {100 * sum(swing[i] > 10 for i in ix) / n:5.2f} %  "
              f"dots {' / '.join('%5.0f' % (1e6 * sum(d[i] > 0 for i in ix) / n) for d in dots)} ppm  error {' / '.join('%4.1f' % (100 * sum(e[i] for i in ix) / light) for e in errors)} %")
    for f in sorted((ROOT / "debug/lighting" / f"cap_{label}").glob(f"{scene}{ON}*burst*.json")):
        d = json.loads(f.read_text(encoding="utf-8")); p = d["accelLive"]["primary"]
        print(f"{label:8} frame {d['frame']['avg']} shade {p.get('shadeGpuMsPerFrame')} denoise {p.get('denoiseGpuMsPerFrame')}")


if __name__ == "__main__":
    main()
