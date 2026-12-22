"""Collects the modpack from the game folder and builds everything the friends use.

    python pack.py            build the repository folder and both installers
Version, list of changes, the GitHub repository and the server address are in release.json,
which itself is never published.
"""
import base64, datetime, hashlib, io, json, os, subprocess, sys, tarfile, urllib.request, zipfile
from pathlib import Path

import build_mod
import nbt

HERE = Path(__file__).resolve().parent
GAME = Path(os.environ["APPDATA"]) / ".tlauncher/legacy/Minecraft/game"
OUT, REPO = HERE / "build", HERE.parent / "github"
EXE, MAC = HERE.parent / "Sborka-Setup.exe", HERE.parent / "Sborka-Mac.sh"
CSC = Path(r"C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe")
MC, LOADER = "26.4.1", "0.20.1"
FABRIC = f"fabric-loader-{LOADER}-{MC}"
REL = json.loads((HERE / "release.json").read_text(encoding="utf-8"))
SERVER = REL["server"]  # goes into the installers only, never to GitHub
PRIVATE = [os.environ["USERNAME"], SERVER, "@gmail", "accesstoken"]
UA = {"User-Agent": "modpack-builder/1.0", "Content-Type": "application/json"}

# Only these settings files are shared. Deliberately left out: voxelsprout (install id),
# sodium-fingerprint (computer id), xaeropatreon, waypoints, accounts, servers other than SERVER.
CONFIGS = [
    "appleskin.json5", "dynamic_fps.json", "entityculling.json", "immediatelyfast.json", "iris.properties",
    "modmenu.json", "MouseTweaks.cfg", "nocroptrample.json", "sodium-extra-options.json", "sodium-options.json",
    "sorted.json", "xaerohud.txt",
    "jade/jade.json", "jade/sort-order.json", "jade/hide-blocks.json", "jade/hide-entities.json",
    "jade/hide-mob-effects.json",
    "sound_physics_remastered/occlusion.properties", "sound_physics_remastered/reflectivity.properties",
    "sound_physics_remastered/soundphysics.properties", "sound_physics_remastered/sound_rates.properties",
    "xaero/minimap/client.cfg", "xaero/minimap/profiles/default.cfg",
    "xaero/minimap/profiles/entity_radar_categories/default.cfg.json",
    "xaero/minimap/profiles/info_display_config/default.cfg.txt",
    "xaero/world-map/client.cfg", "xaero/world-map/profiles/default.cfg",
]
SHADER = ["BSL_v10.1.10.zip.txt"]
# From options.txt: all key binds, plus these. Sound, mouse, FOV, language, FPS limit stay the player's own.
GRAPHICS = [
    "ao", "biomeBlendRadius", "chunkSectionFadeInTime", "cutoutLeaves", "entityDistanceScaling", "entityShadows",
    "preferredGraphicsBackend", "graphicsPreset", "prioritizeChunkUpdates", "gamma", "maxAnisotropyBit",
    "textureFiltering", "improvedFog", "improvedTransparency", "mipmapLevels", "particles", "renderClouds",
    "cloudRange", "renderDistance", "simulationDistance", "vignette", "weatherRadius",
]


def get(url, data=None):
    return urllib.request.urlopen(urllib.request.Request(url, data=data, headers=UA), timeout=30).read()


def zipped(entries):
    """Same input, same bytes: a rebuild without changes gives an identical archive."""
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in entries:
            i = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data)
    return buf.getvalue()


def undated(data):
    """Without the "saved at" line, which changes on every launch."""
    days = tuple(f"#{d} ".encode() for d in ("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"))
    return b"\n".join(l for l in data.splitlines() if not l.startswith(days)) + b"\n"


def downloads():
    files = [f for d in ("mods", "shaderpacks") for f in sorted((GAME / d).iterdir())
             if f.suffix in (".jar", ".zip") and not f.name.startswith("sborka-")]
    hashes = {hashlib.sha512(f.read_bytes()).hexdigest(): f for f in files}
    known = json.loads(get("https://api.modrinth.com/v2/version_files",
                           json.dumps({"hashes": list(hashes), "algorithm": "sha512"}).encode()))
    rows = []
    for h, f in hashes.items():
        if h not in known:
            sys.exit(f"{f.name}: not on Modrinth, cannot be downloaded officially")
        m = next(x for x in known[h]["files"] if x["hashes"]["sha512"] == h)
        rows.append("\t".join([f"{f.parent.name}/{f.name}", m["url"], str(m["size"]), h]))
    return rows


def put(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data if isinstance(data, bytes) else data.encode("utf-8"))


def build_pack(rel):
    jar = build_mod.build(rel["repo"], OUT / "sborka.jar").read_bytes()
    put(REPO / f"mods/sborka-{build_mod.VERSION}.zip", jar)  # the mirror refuses to serve .jar
    rows = downloads() + ["\t".join([f"mods/sborka-{build_mod.VERSION}.jar", f"gh:mods/sborka-{build_mod.VERSION}.zip",
                                     str(len(jar)), hashlib.sha512(jar).hexdigest()])]
    lines = (GAME / "options.txt").read_text(encoding="utf-8").splitlines()
    pairs = dict(l.split(":", 1) for l in lines if ":" in l)
    binds = [l for l in lines if l.startswith("key_")] + ["narratorHotkey:" + pairs["narratorHotkey"]]
    fabric = get(f"https://meta.fabricmc.net/v2/versions/loader/{MC}/{LOADER}/profile/json")
    assert json.loads(fabric)["id"] == FABRIC
    info = f"version={rel['version']}\ndate={datetime.date.today():%d.%m.%Y}\nfabric={FABRIC}\n" + "".join(f"change={c}\n" for c in rel["changes"])

    entries = [("info.txt", info), ("files.tsv", "\n".join(rows) + "\n"), ("binds.txt", "\n".join(binds) + "\n"),
               ("graphics.txt", "\n".join(f"{k}:{pairs[k]}" for k in GRAPHICS) + "\n"),
               ("version.txt", pairs["version"]), ("fabric.json", fabric)]
    for c in CONFIGS:
        data = (GAME / "config" / c).read_bytes()
        if c == "jade/jade.json":
            j = json.loads(data)
            j["history"]["usersHash"] = []
            data = json.dumps(j, ensure_ascii=False, indent=2).encode("utf-8")
        if c.endswith(".properties"):
            data = undated(data)
        entries.append(("overrides/config/" + c, data))
    entries += [("overrides/shaderpacks/" + s, undated((GAME / "shaderpacks" / s).read_bytes())) for s in SHADER if (GAME / "shaderpacks" / s).exists()]

    # nothing personal may end up on GitHub
    blob = b"\n".join(d if isinstance(d, bytes) else d.encode("utf-8") for _, d in entries).lower()
    bad = [w for w in PRIVATE if w.lower().encode() in blob]
    if bad:
        sys.exit(f"personal data found: {bad}")

    pack = zipped(entries)
    path = f"packs/sborka-{rel['version']}.zip"
    # friends compare version numbers, so a published version must never change
    old = subprocess.run(["git", "-C", str(REPO), "show", f"origin/main:{path}"], capture_output=True)
    if old.returncode == 0 and old.stdout != pack:
        sys.exit(f"version {rel['version']} is already published and differs: raise the version in release.json")
    put(REPO / path, pack)
    put(REPO / "latest.txt", info + f"path={path}\nsize={len(pack)}\nsha512={hashlib.sha512(pack).hexdigest()}\n")
    print(f"pack version {rel['version']}: {len(pack) // 1024} KB, {len(rows)} downloads, {len(binds)} binds, {len(entries) - 6} settings files")
    return pack


def build_exe():
    names = ["pack.zip", "server.txt", "repo.txt", "sborka.jar"]
    cmd = [str(CSC), "/nologo", "/target:winexe", "/optimize+", "/codepage:65001", f"/out:{EXE}",
           f"/win32manifest:{HERE / 'app.manifest'}",
           "/r:System.dll", "/r:System.Core.dll", "/r:System.Drawing.dll", "/r:System.Windows.Forms.dll",
           "/r:System.IO.Compression.dll", "/r:System.Web.Extensions.dll", "/r:Microsoft.VisualBasic.dll"]
    cmd += [f"/resource:{OUT / n},{n}" for n in names] + [str(HERE / "Installer.cs")]
    r = subprocess.run(cmd, capture_output=True, text=True, encoding="cp866", errors="replace")
    if r.returncode or r.stdout.strip():
        sys.exit(r.stdout)
    print(f"{EXE.name}: {EXE.stat().st_size // 1024} KB")


def build_mac(repo):
    """One text file: the script itself, then the packed files after __PAYLOAD__."""
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w:gz") as t:
        for n, p in (("pack.zip", OUT / "pack.zip"), ("server.txt", OUT / "server.txt"),
                     ("sborka.jar", OUT / "sborka.jar"), ("setup.pl", HERE / "mac/setup.pl")):
            i = tarfile.TarInfo(n)
            i.size, i.mode = p.stat().st_size, 0o644
            t.addfile(i, io.BytesIO(p.read_bytes()))
    script = (HERE / "mac/install.sh").read_text(encoding="utf-8").replace("@REPO@", repo)
    assert script.endswith("__PAYLOAD__\n") and "\r" not in script
    MAC.write_bytes(script.encode("utf-8") + base64.encodebytes(buf.getvalue()))
    print(f"{MAC.name}: {MAC.stat().st_size // 1024} KB")


def publish_sources():
    put(REPO / "README.md", (HERE / "README-github.md").read_bytes())
    files = [HERE / n for n in ("pack.py", "build_mod.py", "nbt.py", "Installer.cs", "app.manifest", "README-github.md")]
    files += [p for d in ("mac", "mod") for p in (HERE / d).rglob("*") if p.is_file()]
    for f in files:
        put(REPO / "source" / f.relative_to(HERE), f.read_bytes())
    for f in REPO.rglob("*"):
        if f.is_file() and ".git" not in f.parts and any(w.lower().encode() in f.read_bytes().lower() for w in (os.environ["USERNAME"], SERVER)):
            sys.exit(f"personal data found in {f}")


def main():
    rel = REL
    OUT.mkdir(exist_ok=True)
    pack = build_pack(rel)
    put(OUT / "pack.zip", pack)
    put(OUT / "repo.txt", rel["repo"])
    mine = nbt.read((GAME / "servers.dat").read_bytes())["servers"]
    put(OUT / "server.txt", next(x["name"] for x in mine if x["ip"] == SERVER) + "\t" + SERVER)
    build_exe()
    build_mac(rel["repo"])
    publish_sources()


if __name__ == "__main__":
    main()
