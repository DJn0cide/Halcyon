"""Offline check of a Halcyon compute shader: expands #include like ShaderSource does and runs glslc (Vulkan SDK on PATH).
Usage: python tools/shadercheck.py [-DNAME ...] primary.comp [shade.comp ...]   (-D flags go to every shader after them)"""
import os, subprocess, sys, tempfile

D = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'vulkanmod', 'halcyon')

def read(n):
    return open(os.path.join(D, n) if n != 'sway.glsl' else os.path.join(D, '..', 'shaders', 'include', n), encoding='utf-8').read().replace('\r\n', '\n')

ok = True
defs = []
for name in sys.argv[1:]:
    if name.startswith('-D'):
        defs.append(name)
        continue
    out = []
    for line in read(name).split('\n'):
        s = line.strip()
        out.append(read(s[10:-1]) if s.startswith('#include "') and s.endswith('"') else line)
    with tempfile.TemporaryDirectory() as td:
        p = os.path.join(td, name)
        open(p, 'w', encoding='utf-8').write('\n'.join(out))
        r = subprocess.run(['glslc', '--target-env=vulkan1.2', '-fshader-stage=compute', *defs, p, '-o', os.path.join(td, 'x.spv')],
                           capture_output=True, text=True)
        print(name, 'ok' if r.returncode == 0 else 'FAILED\n' + r.stderr[:3000])
        ok &= r.returncode == 0
sys.exit(0 if ok else 1)
