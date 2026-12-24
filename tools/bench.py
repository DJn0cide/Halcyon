#!/usr/bin/env python3
"""Run bench scenes and compare results. Usage and JSON fields: docs/profiler.

  python tools/bench.py run <label> [scene ...] [--repeat N]   -> debug/<label>/<scene>[_n].json
      All scenes run in one game instance. scene@key=value[@key=value] runs a variant with those scene settings (SceneSettings).
  python tools/bench.py compare <dirA> <dirB>
  python tools/bench.py noise <dir>                            spread between repeats
"""
import argparse, json, os, subprocess, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TIMEOUT_S = 900
METRICS = [("frame avg", ("frame", "avg")), ("frame 1% low", ("frame", "low1")),
           ("gpu total", ("gpuMs", "total", "avg"))]


def get(data, path):
    for key in path:
        data = data.get(key, {}) if isinstance(data, dict) else {}
    return data if isinstance(data, (int, float)) else None


def load(folder):
    """{scene: [results]} for every result file in a folder."""
    out = {}
    for f in sorted(Path(folder).glob("*.json")):
        d = json.loads(f.read_text(encoding="utf-8"))
        out.setdefault(d["scene"], []).append(d)
    return out


def mean(runs, path):
    values = [v for v in (get(r, path) for r in runs) if v is not None]
    return sum(values) / len(values) if values else None


def run(args):
    commit = subprocess.run(["git", "describe", "--always", "--dirty"], cwd=ROOT, capture_output=True,
                            text=True).stdout.strip() or "unknown"
    scenes = args.scenes or sorted(p.stem for p in (ROOT / "bench/scenes").glob("*.json"))
    out_dir = ROOT / "debug" / args.label
    out_dir.mkdir(parents=True, exist_ok=True)
    gradlew = str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew"))
    failed = []
    for n in range(1, args.repeat + 1):
        suffix = "" if args.repeat == 1 else f"_{n}"
        names, files = [], []
        for spec in scenes:
            base, *settings = spec.split("@")
            d = json.loads((ROOT / "bench/scenes" / f"{base}.json").read_text(encoding="utf-8"))
            d["name"] = spec + suffix
            d["settings"] = {**d.get("settings", {}), **dict(s.split("=", 1) for s in settings)}
            f = out_dir / f"{spec}{suffix}.scene"
            f.write_text(json.dumps(d), encoding="utf-8")
            names.append(d["name"])
            files.append(f.relative_to(ROOT).as_posix())
        for name in names:
            (out_dir / f"{name}.json").unlink(missing_ok=True)
        cmd = [gradlew, "runClient", "-q", os.environ.get("BENCH_MODS", "-PwithGeoforge"), f"-Pbench={','.join(files)}",
               f"-PbenchOut={out_dir}", f"-PbenchCommit={commit}"]
        log_path = out_dir / f"batch{suffix}.log"
        with open(log_path, "w", encoding="utf-8") as log:
            proc = subprocess.Popen(cmd, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
            try:
                proc.wait(TIMEOUT_S * len(names))
            except subprocess.TimeoutExpired:
                # Only the tree this script started.
                if sys.platform == "win32":
                    subprocess.run(["taskkill", "/T", "/F", "/PID", str(proc.pid)], capture_output=True)
                else:
                    proc.kill()
        for name in names:
            out = out_dir / f"{name}.json"
            if not out.exists():
                failed.append(name)
                print(f"{name}: FAILED, see {log_path}")
                continue
            d = json.loads(out.read_text(encoding="utf-8"))
            warn = "  (chunks never settled)" if d["settleTimedOut"] else ""
            print(f"{name}: {d['frame']['avg']} ms avg, {d['frame']['low1']} ms 1% low, "
                  f"{d['chunks']} chunks{warn}")
    return 1 if failed else 0


def compare(args):
    a, b = load(args.a), load(args.b)
    print("| scene | metric | A ms | B ms | change |\n|---|---|---|---|---|")
    for scene in sorted(a.keys() & b.keys()):
        for label, path in METRICS:
            x, y = mean(a[scene], path), mean(b[scene], path)
            if x is None or y is None:
                continue
            change = f"{(y - x) / x * 100:+.1f}%" if x else "n/a"
            print(f"| {scene} | {label} | {x:.3f} | {y:.3f} | {change} |")
    return 0


def noise(args):
    print("| scene | metric | runs | mean ms | spread |\n|---|---|---|---|---|")
    for scene, runs in sorted(load(args.dir).items()):
        for label, path in METRICS:
            values = [v for v in (get(r, path) for r in runs) if v is not None]
            if len(values) < 2 or not sum(values):
                continue
            m = sum(values) / len(values)
            print(f"| {scene} | {label} | {len(values)} | {m:.3f} | {(max(values) - min(values)) / m * 100:.1f}% |")
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = parser.add_subparsers(required=True)
    r = sub.add_parser("run")
    r.add_argument("label")
    r.add_argument("scenes", nargs="*")
    r.add_argument("--repeat", type=int, default=1)
    r.set_defaults(func=run)
    c = sub.add_parser("compare")
    c.add_argument("a")
    c.add_argument("b")
    c.set_defaults(func=compare)
    n = sub.add_parser("noise")
    n.add_argument("dir")
    n.set_defaults(func=noise)
    args = parser.parse_args()
    sys.exit(args.func(args))


if __name__ == "__main__":
    main()
