#!/usr/bin/env python3
"""Light that comes and goes in a cave nobody touches (docs/profiler/tests.md): photographs over some seconds with the world running (random ticks: vines
grow, berries ripen), each against the median of all. Blurred to about a quarter block (8 px): spots on blocks count, grain does not.
spots: share of the picture off by more than 15 % and 3 of 255; mean and worst photograph. pulse: how unevenly that is spread over time (standard
deviation / mean): spots that come at the same moment give a high one. jump: largest change of the mean brightness between two photographs.

  python tools/breathe.py <label> [scene[@key=value] ...]      default live-tunnel2 live-tunnel4 live-dark live-dim live-dark-fly live-dim-turn
"""
import glob, json, os, subprocess, sys
from PIL import Image, ImageFilter
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from captures import OUT, ROOT
SHOTS, GAP = 40, 8


def main():
    label, scenes = sys.argv[1], sys.argv[2:] or ["live-tunnel2", "live-tunnel4", "live-dark", "live-dim", "live-dark-fly", "live-dim-turn"]
    runs = [s + "".join(k for k in ("@upscaler=fsr4", "@denoiser=halcyon", "@view=shaded", "@alive=1", f"@burst={SHOTS}", f"@gap={GAP}") if k.split("=")[0] + "=" not in s) for s in scenes]
    fsr = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"
    env = dict(os.environ, CAPTURE_PROPS=",".join(x for x in (f"halcyonBenchRecord=1,halcyonCacheStats=true,halcyonFsrDir={fsr.as_posix()}", os.environ.get("CAPTURE_PROPS")) if x))
    subprocess.run([sys.executable, str(ROOT / "tools/captures.py"), "run", label, *runs], cwd=ROOT, env=env, stdout=subprocess.DEVNULL)
    for s, r in zip(scenes, runs):
        files = sorted(glob.glob(str(OUT / label / (glob.escape(r) + "_*.png"))), key=lambda f: int(f.rsplit("~", 1)[1][:-4]) if "~" in f else 0)
        moving = any(k in json.loads((ROOT / f"bench/scenes/{s.split('@')[0]}.json").read_text()) for k in ("shotMovePerFrame", "shotYawPerFrame"))   # then the first photographs settle toward the later ones
        a = [Image.open(f).convert("L").resize((640, 360), Image.BOX).filter(ImageFilter.GaussianBlur(2)).tobytes() for f in files]
        share, up, n = [0] * len(a), 0, len(a[0]) / 100
        for px in zip(*a):
            mid = sorted(px[len(px) // 2:])[len(px) // 4] if moving else sorted(px)[len(px) // 2]; far = max(0.15 * mid, 3)
            if px[0] == mid and max(px) - mid <= far and mid - min(px) <= far: continue
            for k, v in enumerate(px):
                if abs(v - mid) > far: share[k] += 1; up += v > mid
        share = [v / n for v in share]; mean = [sum(v) / len(v) for v in a]
        m = sum(share) / len(share); dev = (sum((v - m) ** 2 for v in share) / len(share)) ** 0.5
        jump = 100 * max(abs(x - y) for x, y in zip(mean, mean[1:])) / (sum(mean) / len(mean))
        print(f"{label:8} {s:24} spots mean {m:5.2f} %  worst {max(share):5.2f} %  bright {up / n / len(a):5.2f} %  pulse {dev / max(m, 1e-3):4.2f}  jump {jump:4.1f} %")
        print("   ", " ".join(f"{v:.1f}" for v in share), flush=True)


if __name__ == "__main__":
    main()
