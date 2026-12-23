"""Builds the additions to Laid to Rest:  python sueta-tela/build.py   (pack.py does it by itself)"""
import json, os, shutil, subprocess, sys, zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import build_mod as B

VERSION = json.loads((HERE / "fabric.mod.json").read_text(encoding="utf-8"))["version"]
FILES = ["fabric.mod.json", "sueta_tela.mixins.json", "assets/laidtorest/lang/ru_ru.json"]


def compile_java(sources, out, extra, work):
    api = next((B.GAME / "mods").glob("fabric-api-*.jar"))
    with zipfile.ZipFile(api) as z:
        for n in z.namelist():
            if n.startswith("META-INF/jars/"):
                z.extract(n, work)
    cp = [B.GAME / "versions/26.4.1/26.4.1.jar", *B.libraries(), *sorted((work / "META-INF/jars").glob("*.jar")), *extra]
    args = work / "args"
    args.write_text('-cp "' + os.pathsep.join(map(str, cp)).replace("\\", "/") + '"', encoding="utf-8")
    r = subprocess.run([str(B.BIN / "javac.exe"), "-encoding", "UTF-8", "--release", "25", "-Xlint:all,-classfile,-processing", "-proc:none",
                        f"@{args}", "-d", str(out), *map(str, sources)], capture_output=True, text=True, encoding="utf-8", errors="replace")
    print((r.stdout + r.stderr).strip()[:5000] or "compiled without warnings")
    if r.returncode:
        sys.exit(1)


def pack(jar, root, classes, names):
    """Same input, same bytes, as in build_mod."""
    with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
        for name, file in [(n, root / n) for n in names] + [(c.relative_to(classes).as_posix(), c) for c in sorted(classes.rglob("*.class"))]:
            i = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, file.read_bytes())


def build(out):
    work = HERE.parent / "build/sueta-tela"
    shutil.rmtree(work, ignore_errors=True)
    (work / "classes").mkdir(parents=True)
    compile_java(sorted((HERE / "src").rglob("*.java")), work / "classes", [next((B.GAME / "mods").glob("laidtorest-*.jar"))], work)
    pack(out, HERE, work / "classes", FILES)
    return out


if __name__ == "__main__":
    print(build(HERE.parent / f"build/sueta-tela-{VERSION}.jar"))
