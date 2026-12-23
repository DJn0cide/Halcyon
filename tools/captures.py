"""M3 3.6: scripted reference captures and image comparison (docs/plans/M3/captures.md).

  python tools/captures.py run <label> [--validate] [--m4] [scene ...]    photograph the reference scenes into debug/lighting/reference/<label>/
                                                      --validate: run with the Vulkan validation layers and print the VUID count per scene
  python tools/captures.py compare <labelA> <labelB>  per image: MAE, RMSE, PSNR (sRGB, of 255) and SSIM (luma), for every image in both
  python tools/captures.py list                       the scenes of the set

Run without -I (needs Pillow). The metrics are written here from their published formulas (no code or dependency taken), so there is no
licence to track: MAE/RMSE/PSNR as in tools/imgdiff.py; SSIM of Wang et al. 2004 on 8x8 blocks of the luma at half size, constants
(0.01*255)^2 and (0.03*255)^2, mean over blocks.
"""
import json, math, os, shutil, subprocess, sys
from pathlib import Path
from PIL import Image, ImageChops, ImageMath

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "debug" / "lighting" / "reference"
# One entry per scene of the reference set; every scene file sets debugView "reference" and its own views.
SCENES = ["reference-open", "reference-forest", "reference-village", "reference-cave", "reference-water", "sky-noon", "sky-sunset",
          "sky-night", "lights-ref", "lights-many-ref", "pbr-rig", "cornell"]
M4_SCENES = ["m4-pond", "m4-window-day", "m4-window-night", "m4-glass-stack","m4-refract", "m4-ice", "m4-underwater", "reference-water", "reference-village"]   # 4.0 (plans/M4)


def shots_of(scene):
    d = json.loads((ROOT / "bench/scenes" / f"{scene.split('@')[0]}.json").read_text(encoding="utf-8"))
    return [f"{scene}_{v['name']}" for v in d.get("views", [])]


def run(label, scenes, validate=False):
    dest = OUT / label
    dest.mkdir(parents=True, exist_ok=True)
    env = dict(os.environ, ORG_GRADLE_PROJECT_halcyonAccel="true", ORG_GRADLE_PROJECT_halcyonPrimary="true",
               ORG_GRADLE_PROJECT_halcyonCaveCut="0")   # the reference never shares the 2.2b cut's holes (plans/M2/README.md)
    for k in ("halcyonDebugView", "halcyonValidation", "halcyonRes", "halcyonFurnace", "halcyonBounces"):
        env.pop("ORG_GRADLE_PROJECT_" + k, None)
    if validate:
        env["ORG_GRADLE_PROJECT_halcyonValidation"] = "true"
    # CAPTURE_PROPS="halcyonJitter=18,halcyonBounces=2": extra Gradle properties (an env var named ORG_GRADLE_PROJECT_x is upper-cased by Python on Windows and ignored)
    for kv in filter(None, os.environ.get("CAPTURE_PROPS", "").split(",")):
        k, _, v = kv.partition("=")
        env["ORG_GRADLE_PROJECT_" + k] = v
    prefix = f"debug/lighting/shots/cap_{label}"
    env["ORG_GRADLE_PROJECT_halcyonShots"] = prefix
    # one game instance for all of them (bench.py)
    r = subprocess.run([sys.executable, "-I", str(ROOT / "tools/bench.py"), "run", f"lighting/cap_{label}", *scenes],
                       cwd=ROOT, env=env, capture_output=True, text=True)
    vu = ""
    if validate:
        log = ROOT / "debug" / "lighting" / f"cap_{label}" / "batch.log"
        alltext = log.read_text(encoding="utf-8", errors="replace").splitlines() if log.exists() else None
        lines = [l for l in alltext if "VUID" in l] if alltext is not None else None
        # AMD's FSR runtime: its own internal images (rw_spd_mip*, rw_dilated_motion_vectors...) have a different format than its shaders declare. Not ours, counted apart.
        amd = [l for l in alltext or [] if "OpTypeImage that has a Format operand" in l and 'variable "rw_' in l]
        if lines is not None: lines = [l for l in lines if "has now been reported" not in l]   # the layer's duplicate-limit notice repeats a message already counted
        # FSR 4.1 ML also creates NVIDIA-path shader modules (SPV_NV_cooperative_matrix2: invalid on this card) and shows the same internal-image formats: in a run where the FSR runtime
        # loaded, these ids are AMD's, not ours (our own shaders raised none of them in the FSR 3 / bilinear runs). Counted apart.
        amd_ids = ("pCode-08737", "pCode-08740", "pCode-08742", "OpImageWrite-08795", "OpTypeImage-06924")
        fsr_run = any("[Halcyon] FSR providers" in l for l in alltext or [])
        amd_v = [l for l in lines or [] if fsr_run and any(i in l for i in amd_ids)]
        if amd_v: lines = [l for l in lines if l not in amd_v]
        amd_n = max(len(amd), len(amd_v))
        # The screenshot readback itself (swapchain image without TRANSFER_SRC) raises these three per photograph: known, not the renderer.
        known = [l for l in lines or [] if "oldLayout-01212" in l or "srcImage-00186" in l]
        n = -1 if lines is None else len(lines) - len(known)
        vu = f"  VUID {n}" + (f" (+{len(known)} from the screenshot readback)" if known else "") + (f" (+{amd_n} inside AMD's FSR runtime)" if amd_n else "") + ("" if n == 0 else "  <-- validation messages, see " + str(log))
        print(f"validation, whole run:{vu}")
    for scene in scenes:
        got = 0
        for s in shots_of(scene):
            src = ROOT / "run" / f"{prefix}_{s}.png"
            if src.exists():
                shutil.move(str(src), str(dest / f"{s}.png"))
                got += 1
                for more in (ROOT / "run" / prefix).parent.glob(f"{Path(prefix).name}_{s}~*.png"):   # @burst: the frames after it
                    shutil.move(str(more), str(dest / more.name.removeprefix(f"{Path(prefix).name}_")))
        print(f"{scene}: {got}/{len(shots_of(scene))} images", "" if got or not shots_of(scene) else "  FAILED: " + r.stdout[-200:])


def luma(im):
    g = im.convert("L")
    g = g.resize((g.width // 2, g.height // 2), Image.BILINEAR)
    return g.crop((0, 0, g.width // 8 * 8, g.height // 8 * 8)).convert("F")


def ssim(a, b):
    c1, c2 = (0.01 * 255) ** 2, (0.03 * 255) ** 2
    x, y = luma(a), luma(b)
    calc = lambda f, *im: ImageMath.lambda_eval(lambda v: f(*(v[str(i)] for i in range(len(im)))), **{str(i): m for i, m in enumerate(im)})
    mul = lambda p, q: calc(lambda u, v: u * v, p, q).reduce(8)   # means over 8x8 blocks
    mx, my, xx, yy, xy = x.reduce(8), y.reduce(8), mul(x, x), mul(y, y), mul(x, y)
    k = 64 / 63
    s = calc(lambda mx, my, xx, yy, xy: ((mx * my * 2 + c1) * ((xy - mx * my) * (2 * k) + c2))
             / ((mx * mx + my * my + c1) * ((xx - mx * mx + yy - my * my) * k + c2)), mx, my, xx, yy, xy)
    return s.resize((1, 1), Image.BOX).getpixel((0, 0))


def metrics(pa, pb):
    a, b = Image.open(pa).convert("RGB"), Image.open(pb).convert("RGB")
    if a.size != b.size:
        return None
    hist = ImageChops.difference(a, b).histogram()   # exact: 256 bins per channel
    n = a.width * a.height * 3
    mae, rmse = sum(i % 256 * c for i, c in enumerate(hist)) / n, math.sqrt(sum((i % 256) ** 2 * c for i, c in enumerate(hist)) / n)
    psnr = float("inf") if rmse == 0 else 20 * math.log10(255 / rmse)
    return mae, rmse, psnr, ssim(a, b)


def compare(la, lb):
    names = sorted(p.name for p in (OUT / la).glob("*.png") if (OUT / lb / p.name).exists())
    print(f"{'image':36} {'MAE':>7} {'RMSE':>7} {'PSNR dB':>8} {'SSIM':>6}")
    skipped = 0
    for nme in names:
        m = metrics(OUT / la / nme, OUT / lb / nme)
        print(f"{nme[:-4]:36} " + ("size differs" if m is None else f"{m[0]:7.3f} {m[1]:7.3f} {m[2]:8.2f} {m[3]:6.4f}"))
        skipped += m is None
    if skipped or not names:
        print(f"!! {skipped} of {len(names)} pictures NOT compared (another size): the runs had different windows")


if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["run"]:
        rest = [x for x in a[2:] if not x.startswith("--")]
        run(a[1], rest or (M4_SCENES if "--m4" in a else SCENES), "--validate" in a)
    elif a[:1] == ["compare"]:
        compare(a[1], a[2])
    elif a[:1] == ["list"]:
        print("\n".join(SCENES))
    else:
        sys.exit(__doc__)
