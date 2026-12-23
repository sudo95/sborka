"""Shows what a new version changes compared with the published one:  python diffpack.py"""
import difflib, json, sys, zipfile

import pack

sys.stdout.reconfigure(encoding="utf-8")
old = pack.published()
with zipfile.ZipFile(pack.OUT / "pack.zip") as z:
    new = {n: z.read(n) for n in z.namelist()}
print("added:", sorted(new.keys() - old.keys()), "removed:", sorted(old.keys() - new.keys()))
for n in sorted(new.keys() & old.keys()):
    if new[n] != old[n]:
        d = [l[:160] for l in difflib.unified_diff(old[n].decode("utf-8").splitlines(), new[n].decode("utf-8").splitlines(), lineterm="", n=0) if l[:2] not in ("--", "++", "@@")]
        print("==", n, *d[:40], sep="\n   ")
