#!/usr/bin/env python3
"""Writes the lamp field scenes of the light tree (docs/plans/M5/lights.md, L0): the same floor and view, 64 / 256 / 1024 / 4096 lanterns.
Blocks go only where there is air (keep / masked) and the cleanup takes only the two kinds of block the rig placed. Run once; the scenes are committed."""
import json
from pathlib import Path
OUT = Path(__file__).resolve().parent.parent / "bench/scenes"
X, Y, Z, SIZE = 3840, 600, -1860, 192
FLOOR, WALL = "chiseled_tuff_bricks", "polished_tuff"


def rig(side):
    step = SIZE // side
    r = ["weather clear", f"tp @p {X + 96} {Y + 7} {Z + 2} 0 14", "gamemode creative @p"]
    r += [f"fill {X + a} {Y} {Z} {X + a + 95} {Y} {Z + SIZE - 1} {FLOOR} keep" for a in (0, 96)]
    # a few walls, for shadows
    r += [f"fill {X + 40 + 32 * i} {Y + 1} {Z + 22 + 24 * i} {X + 58 + 32 * i} {Y + 5} {Z + 22 + 24 * i} {WALL} keep" for i in range(4)]
    r += [f"setblock {X + 1} {Y + 1} {Z + 1} lantern keep"]
    n = 1
    while n < side:   # double the row, then double the rows
        w = n * step
        r.append(f"clone {X + 1} {Y + 1} {Z + 1} {X + w} {Y + 1} {Z + 1} {X + 1 + w} {Y + 1} {Z + 1} filtered lantern")
        n *= 2
    n = 1
    while n < side:
        w = n * step
        r.append(f"clone {X} {Y + 1} {Z + 1} {X + SIZE - 1} {Y + 1} {Z + w} {X} {Y + 1} {Z + 1 + w} filtered lantern")
        n *= 2
    return r


def cleanup():
    r = [f"fill {X} {Y + 1} {Z} {X + SIZE - 1} {Y + 1} {Z + SIZE - 1} air replace lantern", f"fill {X} {Y + 1} {Z} {X + SIZE - 1} {Y + 5} {Z + 23} air replace {WALL}"]
    r[1:] = [f"fill {X + 40 + 32 * i} {Y + 1} {Z + 22 + 24 * i} {X + 58 + 32 * i} {Y + 5} {Z + 22 + 24 * i} air replace {WALL}" for i in range(4)]
    r[0:1] = [f"fill {X + a} {Y + 1} {Z} {X + a + 95} {Y + 1} {Z + SIZE - 1} air replace lantern" for a in (0, 96)]
    return r + [f"fill {X + a} {Y} {Z} {X + a + 95} {Y} {Z + SIZE - 1} air replace {FLOOR}" for a in (0, 96)]


for side in (8, 16, 32, 64):
    s = {"name": f"lights-f{side * side}", "position": [X + 96, Y + 7, Z + 2, 0, 14], "time": 18000, "hideGui": True, "warmupSeconds": 14, "recordSeconds": 4,
         "debugView": "shaded", "shotFrames": 300, "rig": rig(side), "cleanup": cleanup(), "views": [{"name": "a", "yaw": 0, "pitch": 14}]}
    (OUT / f"{s['name']}.json").write_text(json.dumps(s, indent=1) + "\n", encoding="utf-8")
