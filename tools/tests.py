#!/usr/bin/env python3
"""The two test sizes (CLAUDE.md, "Test weight"): a step in about a minute, a milestone in ten at most. docs/profiler/tests.md.

  python tools/tests.py step [scene ...]            one game launch: the forest cost, or the scenes the change can reach
  python tools/tests.py milestone <label> [--against <label>]   pictures with validation, cost and the flight, white furnace

--far-pictures: all pictures once more with far land on, after a change to farwalk.glsl or FarLand (only that long run lost the card, 2026-12-23).
--samples N: samples per pixel of a reference picture (default 256; 2048 for a ground truth worth keeping, outside the time limits).

TEST_PROPS="geoforgeJar=F:/.../geoforge-0.1.0.jar,key=value": Gradle properties for every launch.
Run without -I (captures.py needs Pillow).
"""
import json, os, subprocess, sys, time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FSR = ROOT / "FidelityFX-SDK-2.4.0/Kits/FidelityFX/signedbin"
SAMPLES = 256
FOREST = "m4-cost-f@upscaler=fsr4"
PICTURES = ["plaza-reset", "reference-open", "reference-forest", "reference-village", "reference-cave", "reference-water", "sky-noon", "sky-sunset",
            "sky-night", "lights-ref", "lights-many-ref", "pbr-rig", "cornell", "m4-pond", "m4-window-day", "m4-window-night",
            "m4-glass-stack", "m4-refract", "m4-ice", "m4-underwater", "m4-mirror", "canopy-light", "foliage-light", "m4-motion",
            "m4-motent-m", "m4-motent-k", "m47-motion", "m4-sig-f", "m4-sig-w", "settings-performance"]
COST = [FOREST, "m4-up-water@upscaler=fsr4", "m4-cost-under@upscaler=fsr4", "m4-up-night@upscaler=fsr4", 
        "m46-cave2@upscaler=fsr4", "lights-many@upscaler=fsr4", "lights-rig@upscaler=fsr4", "m4-cost-f"]
# what the player sees, denoised and upscaled: the sun, the water's surface from below, a cave lit by glow berries
SEEN = [s + "@upscaler=fsr4@denoiser=halcyon@view=shaded" for s in ("sun-disc", "under-up", "cave-berry", "m5-offview", "m5-offview-mirror", "night-forest", "time-jump@late=20")]
# far land (docs/plans/M7/far-land.md) in launches of its own: everything else runs without it, so pictures stay comparable and nothing waits for tiles
FAR = [s + "@upscaler=fsr4@denoiser=halcyon" for s in ("far-coast", "far-mountain", "far-river", "far-ice", "far-flight", "far-dusk", "far-mirror", "far-lamps", "far-cavern-big", "far-dive", "far-above")]
# the real sky (docs/plans/M3/astronomy.md); every other scene has the sun straight over the equator and a full moon opposite, so old pictures stay comparable
ASTRO = [s + "@upscaler=fsr4@denoiser=halcyon" for s in ("astro-new", "astro-full", "astro-crescent", "astro-noon", "astro-sun-eclipse", "astro-moon-eclipse")]
FURNACE = ["furnace-box", "pbr-rig", "reference-forest"]


def capture(label, scenes, props, samples, validate=False):
    start = time.time()
    all_props = {"halcyonSwayTime": "10", "halcyonBenchSamples": str(samples), "halcyonBenchRecord": "3", "halcyonBenchFlight": "20", "halcyonFar": "false", "halcyonPlainSky": "true", **props}
    all_props.update(x.split("=", 1) for x in os.environ.get("TEST_PROPS", "").split(",") if x)
    if FSR.is_dir():
        all_props.setdefault("halcyonFsrDir", FSR.as_posix())
    env = dict(os.environ, CAPTURE_PROPS=",".join(f"{k}={v}" for k, v in all_props.items()))
    cmd = [sys.executable, str(ROOT / "tools/captures.py"), "run", label, *(["--validate"] if validate else []), *scenes]
    subprocess.run(cmd, cwd=ROOT, env=env)
    print(f"-- {label}: {time.time() - start:.0f} s", flush=True)


def black(label):
    """The sun's disc must be white and nothing seen from under water at noon may be black (both were, 2026-12-22)."""
    from PIL import Image
    folder = ROOT / "debug/lighting/reference" / label
    for scene in ("sun-disc", "under-up"):
        for f in sorted(folder.glob(f"{scene}@*.png")):
            hist = Image.open(f).convert("L").histogram()
            dark, white = sum(hist[:3]) / sum(hist), sum(hist[250:])
            print(f"{'ok  ' if dark < 0.001 and white > 40 else 'FAIL'} {scene:10} black {100 * dark:.2f} %  white {white} px (the sun)")


def costs(label):
    for f in sorted((ROOT / "debug/lighting" / f"cap_{label}").glob("*.json")):
        d = json.loads(f.read_text(encoding="utf-8"))
        p = d.get("accelLive", {}).get("primary", {})
        print(f"{f.stem:48} frame {d['frame']['avg']:6} low1 {d['frame'].get('low1')} shade {p.get('shadeGpuMsPerFrame')}")


def main():
    start = time.time()
    args = sys.argv[1:]
    samples = SAMPLES
    if "--samples" in args:
        i = args.index("--samples")
        samples = int(args[i + 1])
        del args[i:i + 2]
    far_pictures = PICTURES if "--far-pictures" in args else []
    args = [a for a in args if a != "--far-pictures"]
    if args[:1] == ["step"]:
        scenes = args[1:] or [FOREST]   # the forest, or the scene the change can reach; both fit in a minute
        for old in (ROOT / "debug/lighting/cap_step").glob("*.json"):
            old.unlink()   # costs() prints every result in the folder
        capture("step", scenes, {}, samples)
        costs("step")
    elif args[:1] == ["milestone"] and len(args) >= 2:
        label = args[1]
        capture(label, PICTURES + SEEN, {"halcyonBenchRecord": "1"}, samples, validate=True)
        capture(label + "-cost", COST + ["walk-away"], {}, samples)
        capture(label + "-far", FAR + SEEN + far_pictures, {"halcyonFar": "true"}, samples, validate=True)
        capture(label + "-astro", ASTRO, {"halcyonFar": "true", "halcyonPlainSky": "false", "halcyonLatitude": "40"}, samples, validate=True)
        compare = None   # alongside the furnace launch, which is not timed
        if "--against" in args:
            compare = subprocess.Popen([sys.executable, str(ROOT / "tools/captures.py"), "compare", args[args.index("--against") + 1], label],
                                       cwd=ROOT, stdout=subprocess.PIPE, text=True)
        capture(label + "-furnace", FURNACE, {"halcyonFurnace": "true", "halcyonRefBounces": "32", "halcyonBenchProbe": "true"}, min(samples, 128))   # only averages are read
        black(label)
        costs(label + "-cost")
        costs(label + "-far")
        for png in sorted((ROOT / "debug/lighting/reference" / f"{label}-furnace").glob("*.png")):
            subprocess.run([sys.executable, "-W", "ignore", str(ROOT / "tools/furnace.py"), str(png)], cwd=ROOT)
        if compare:
            print(compare.communicate()[0])
    else:
        sys.exit(__doc__)
    print(f"== total {time.time() - start:.0f} s")


if __name__ == "__main__":
    main()
