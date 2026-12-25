"""Compiles the updater mod with the Java that comes with the game."""
import json, os, shutil, subprocess, sys, zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
LEGACY = Path(os.environ["APPDATA"]) / ".tlauncher/legacy/Minecraft"
GAME = LEGACY / "game"
BIN = LEGACY / "jre/java-runtime-epsilon/windows-x64/java-runtime-epsilon/bin"
VERSION = json.loads((HERE / "mod/fabric.mod.json").read_text(encoding="utf-8"))["version"]


def libraries():
    j = json.loads((GAME / "versions/fabric-loader-0.20.1-26.4.1/fabric-loader-0.20.1-26.4.1.json").read_text(encoding="utf-8"))
    seen = []
    for l in j["libraries"]:
        rules = l.get("rules")
        if rules and not any(r["action"] == "allow" and r.get("os", {}).get("name", "windows") == "windows" for r in rules):
            continue
        n = l["name"].split(":")
        p = GAME / "libraries" / (l.get("downloads", {}).get("artifact", {}).get("path") or f"{n[0].replace('.', '/')}/{n[1]}/{n[2]}/{'-'.join(n[1:])}.jar")
        if p.exists() and p not in seen:
            seen.append(p)
    return seen


def build(repo, out, extra=()):
    work = HERE / "build/mod"
    shutil.rmtree(work, ignore_errors=True)
    (work / "classes").mkdir(parents=True)
    api = next((GAME / "mods").glob("fabric-api-*.jar"))
    with zipfile.ZipFile(api) as z:
        for n in z.namelist():
            if n.startswith("META-INF/jars/") and any(m in n for m in ("screen-api", "api-base", "lifecycle", "item-api")):
                z.extract(n, work)
    atlas = [*(GAME / "mods").glob("peptics-atlas-map-*.jar"), *(HERE / "build/atlas").glob("*.jar")][:1]  # the map that Karta fills
    cp = [GAME / "versions/26.4.1/26.4.1.jar", *libraries(), *work.glob("META-INF/jars/*.jar"), *atlas]
    args = work / "args"
    args.write_text('-cp "' + os.pathsep.join(map(str, cp)).replace("\\", "/") + '"', encoding="utf-8")
    src = [str(p) for p in (HERE / "mod/src").rglob("*.java")] + [str(e) for e in extra]
    r = subprocess.run([str(BIN / "javac.exe"), "-encoding", "UTF-8", "--release", "25", "-Xlint:all,-classfile,-processing", "-proc:none", f"@{args}",
                        "-d", str(work / "classes"), *src], capture_output=True, text=True, encoding="utf-8", errors="replace")
    print((r.stdout + r.stderr).strip()[:6000] or "mod compiled without warnings")
    if r.returncode:
        sys.exit(1)
    out.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        def add(name, data):
            i = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data)
        add("fabric.mod.json", (HERE / "mod/fabric.mod.json").read_bytes())
        add("sborka.mixins.json", (HERE / "mod/sborka.mixins.json").read_bytes())
        add("sborka.properties", f"repo={repo}\n")
        for a in sorted(p for p in (HERE / "mod/assets").rglob("*") if p.is_file()):
            add(a.relative_to(HERE / "mod").as_posix(), a.read_bytes())
        for c in sorted((work / "classes").rglob("*.class")):
            add(c.relative_to(work / "classes").as_posix(), c.read_bytes())
    return out


if __name__ == "__main__":
    print(build(sys.argv[1], HERE / f"build/sborka-{VERSION}.jar"))
