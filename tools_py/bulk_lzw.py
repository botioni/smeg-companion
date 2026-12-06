import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rs_lzw import rs_decompress

src, dst = sys.argv[1], sys.argv[2]
os.makedirs(dst, exist_ok=True)
ok = bad = 0
for root, _, files in os.walk(src):
    for f in files:
        if not (f.upper().endswith(".TOP") or f.upper().endswith(".S_C") or f.upper().endswith(".LZW")):
            continue
        p = os.path.join(root, f)
        d = open(p, "rb").read()
        if d[:2] != b"RS":
            print("skip (no RS)", p); continue
        out, unc, blocks, st = rs_decompress(d)
        sub = os.path.relpath(root, src).replace(os.sep, "_")
        op = os.path.join(dst, sub + "__" + f + ".bin")
        open(op, "wb").write(out)
        if len(out) == unc:
            ok += 1
        else:
            bad += 1
            print("MISMATCH", p, len(out), unc, st)
print("ok", ok, "bad", bad)
