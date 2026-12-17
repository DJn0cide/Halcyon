#!/usr/bin/env python3
"""Keeps CODEMAP.md in step with the code.

CODEMAP.md holds one entry per source file: a hand-written summary plus an
auto-generated outline (declarations with line numbers) between
<!-- auto --> and <!-- /auto --> markers. Running this script:
  * refreshes every auto outline from the current sources,
  * keeps all hand-written text,
  * adds a stub entry (summary "TODO") for files that have none,
  * lists entries whose file no longer exists under "## Stale entries".

Usage: python tools/codemap.py [--check]   (run from the repo root)
--check exits 1 if anything would change (stubs, stale or moved lines).
"""
import os, re, sys

ROOT = os.getcwd()
MAP = os.path.join(ROOT, "CODEMAP.md")
CFG = os.path.join(ROOT, "tools", "codemap.cfg")

def load_cfg():
    inc, exc, brief = [], [], []
    for line in open(CFG, encoding="utf-8"):
        line = line.split("#", 1)[0].strip()
        if not line:
            continue
        kind, pat = line.split(None, 1)
        {"include": inc, "exclude": exc, "brief": brief}[kind].append(pat)
    return inc, exc, brief

def match(path, pats):
    return any(re.search(p, path) for p in pats)

EXTS = (".java", ".comp", ".glsl", ".vsh", ".fsh", ".gradle", ".json")

def files(inc, exc):
    out = []
    for base in inc:
        full = os.path.join(ROOT, base)
        if os.path.isfile(full):
            out.append(base)
            continue
        for dp, dn, fn in os.walk(os.path.join(ROOT, base)):
            dn[:] = sorted(d for d in dn if d not in ("build", ".gradle", "run"))
            for f in sorted(fn):
                p = os.path.relpath(os.path.join(dp, f), ROOT).replace("\\", "/")
                if f.endswith(EXTS) and not match(p, exc):
                    out.append(p)
    return out

J_TYPE = re.compile(r"^\s*(?:public |protected |private |static |final |abstract |sealed |non-sealed )*(class|interface|enum|record|@interface)\s+(\w+)")
J_METH = re.compile(r"^\s*(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:public|protected|private|static|final|abstract|synchronized|native|default|strictfp)\s+)*(?:<[^>]+>\s+)?[\w.<>\[\], ?]+\s+([\w$]+)\s*\(([^)]*)\)?")
J_SKIP = {"if", "for", "while", "switch", "catch", "return", "new", "else", "throw", "synchronized", "try", "super", "this"}
G_FUNC = re.compile(r"^\s*(?:highp |mediump |lowp )?(void|float|int|uint|bool|[iu]?vec[234]|mat[234]|[A-Z]\w*)\s+(\w+)\s*\(([^)]*)\)?\s*\{?\s*$")
G_BIND = re.compile(r"layout\s*\(([^)]*binding\s*=\s*\d+[^)]*)\)\s*(?:uniform|buffer|readonly|writeonly|restrict|coherent|\s)*\s*(\w+)\s+(\w+)")
G_PUSH = re.compile(r"layout\s*\(\s*push_constant")
G_INCL = re.compile(r'#include\s+"([^"]+)"')
SECTION = re.compile(r"^\s*//\s*(?:-{3,}|={3,}|#+)\s*(.*?)\s*(?:-{3,}|={3,})?\s*$")

def doc_before(lines, i):
    """First sentence of the comment block right above line i (if any)."""
    j = i - 1
    while j >= 0 and lines[j].strip().startswith("@"):
        j -= 1
    block = []
    while j >= 0:
        s = lines[j].strip()
        if s.startswith(("//", "*", "/*", "*/")):
            block.append(s)
            j -= 1
        else:
            break
    text = " ".join(re.sub(r"^(/\*\*?|\*/|\*|//)\s?", "", s) for s in reversed(block)).strip()
    text = re.sub(r"\{@\w+ ([^}]*)\}", r"\1", text).replace("*/", "").strip()
    if not text:
        return ""
    safe = re.sub(r"\b(e\.g|i\.e|etc|vs|approx)\.", lambda a: a.group(0).replace(".", "\x00"), text)
    m = re.match(r"(.+?[.!?])(\s|$)", safe)
    t = (m.group(1) if m else safe).replace("\x00", ".")
    return t if len(t) <= 110 else t[:107] + "..."

def short(args):
    args = re.sub(r"\s+", " ", args or "").strip()
    names = []
    for a in args.split(","):
        a = a.strip()
        if a:
            names.append(a.split()[-1].strip("[]"))
    s = ", ".join(names)
    return s if len(s) <= 40 else s[:37] + "..."

def outline(path, brief):
    try:
        lines = open(os.path.join(ROOT, path), encoding="utf-8", errors="replace").read().splitlines()
    except OSError:
        return []
    out = []
    java = path.endswith(".java")
    glsl = path.endswith((".comp", ".glsl", ".vsh", ".fsh"))
    depth = 0
    for i, raw in enumerate(lines):
        s = raw.strip()
        ln = i + 1
        sec = SECTION.match(raw)
        if sec and sec.group(1) and len(sec.group(1)) > 2:
            out.append(f"L{ln} — {sec.group(1)}")
        elif java:
            if s.startswith(("//", "*", "/*", "import ", "package ", "return ", "throw ", "new ", "else ", "case ", "yield ")):
                pass
            else:
                m = J_TYPE.match(raw)
                if m:
                    d = doc_before(lines, i)
                    out.append(f"L{ln} {m.group(1)} `{m.group(2)}`" + (f" — {d}" if d else ""))
                elif not brief and depth <= 2 and "=" not in s.split("(")[0]:
                    m = J_METH.match(raw)
                    if m and m.group(1) not in J_SKIP and (not s.endswith(";") or depth == 1):
                            d = doc_before(lines, i)
                            out.append(f"L{ln} `{m.group(1)}({short(m.group(2))})`" + (f" — {d}" if d else ""))
        elif glsl:
            if G_PUSH.search(raw):
                out.append(f"L{ln} push constants")
            m = G_BIND.search(raw)
            if m:
                b = re.search(r"binding\s*=\s*(\d+)", m.group(1)).group(1)
                out.append(f"L{ln} binding {b}: {m.group(2)} `{m.group(3)}`")
            m = G_INCL.search(raw)
            if m:
                out.append(f"L{ln} include {m.group(1)}")
            m = G_FUNC.match(raw)
            if m and depth == 0 and m.group(2) not in ("if", "for", "while", "return"):
                d = doc_before(lines, i)
                out.append(f"L{ln} `{m.group(2)}({short(m.group(3))})`" + (f" — {d}" if d else ""))
        code = re.sub(r'"(?:\\.|[^"\\])*"', "", raw.split("//", 1)[0])
        depth += code.count("{") - code.count("}")
    return out

ENTRY = re.compile(r"^### `([^`]+)`\s*$")
GROUP = re.compile(r"^## (`|Stale entries)")

def parse(text):
    """Split CODEMAP.md into head text, entries {path: hand text}, order."""
    head, entries, order, cur, buf = [], {}, [], None, []
    skip = False
    for line in text.splitlines():
        m = ENTRY.match(line)
        if m or GROUP.match(line):
            if cur:
                entries[cur] = "\n".join(buf).strip("\n")
            cur, buf = (m.group(1), []) if m else (None, [])
            if m:
                order.append(m.group(1))
            else:
                head.append(line)
            continue
        if cur is None:
            head.append(line)
            continue
        if line.strip() == "<!-- auto -->":
            skip = True
        elif line.strip() == "<!-- /auto -->":
            skip = False
        elif not skip:
            buf.append(line)
    if cur:
        entries[cur] = "\n".join(buf).strip("\n")
    return head, entries, order

def section_of(path, groups):
    best = ""
    for g in groups:
        if path.startswith(g) and len(g) > len(best):
            best = g
    return best

def main():
    check = "--check" in sys.argv
    inc, exc, brief = load_cfg()
    srcs = files(inc, exc)
    old = open(MAP, encoding="utf-8").read() if os.path.exists(MAP) else "# Code map\n"
    head, entries, order = parse(old)
    # Head = everything up to the first "## " group heading; group headings are rebuilt.
    head_text = []
    for line in head:
        if GROUP.match(line):
            break
        head_text.append(line)
    groups = {}
    for line in old.splitlines():
        m = re.match(r"^## `([^`]+)`(.*)$", line)
        if m:
            groups[m.group(1)] = m.group(2)
    out = ["\n".join(head_text).rstrip(), ""]
    by_group = {}
    for p in srcs:
        g = os.path.dirname(p) + "/"
        by_group.setdefault(g, []).append(p)
    stubs = 0
    for g in sorted(by_group):
        out.append(f"## `{g}`{groups.get(g, '')}")
        out.append("")
        for p in by_group[g]:
            hand = entries.get(p)
            if not hand:
                hand = "TODO: summary." if "halcyon" in p or not p.startswith("src/main/") else "Upstream VulkanMod."
                stubs += 1
            out.append(f"### `{p}`")
            out.append(hand)
            ol = outline(p, match(p, brief))
            if ol:
                out.append("<!-- auto -->")
                out += [f"- {x}" for x in ol]
                out.append("<!-- /auto -->")
            out.append("")
    stale = [p for p in order if p not in srcs]
    if stale:
        out.append("## Stale entries")
        out.append("")
        for p in stale:
            out.append(f"### `{p}`")
            out.append(entries[p])
            out.append("")
    new = "\n".join(out).rstrip() + "\n"
    if check:
        sys.exit(0 if new == old else 1)
    open(MAP, "w", encoding="utf-8", newline="\n").write(new)
    print(f"{len(srcs)} files, {stubs} stubs, {len(stale)} stale, {len(new.splitlines())} lines")

main()
