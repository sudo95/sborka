"""Collects the modpack from the game folder and builds everything the friends use.

    python pack.py            build the repository folder and both installers
Version, list of changes, the GitHub repository and the server address are in release.json,
which itself is never published.
"""
import base64, datetime, hashlib, importlib.util, io, json, os, re, subprocess, sys, tarfile, urllib.request, zipfile
from pathlib import Path

import build_mod
import nbt

HERE = Path(__file__).resolve().parent


def builder(folder):
    spec = importlib.util.spec_from_file_location("build_" + folder.replace("-", "_"), HERE / folder / "build.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


build_tela, build_zhitel, build_truba = builder("sueta-tela"), builder("zhitel"), builder("truba")

GAME = Path(os.environ["APPDATA"]) / ".tlauncher/legacy/Minecraft/game"
OUT, REPO = HERE / "build", HERE.parent / "github"
EXE, MAC = HERE.parent / "Sborka-Setup.exe", HERE.parent / "Sborka-Mac.sh"
CSC = Path(r"C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe")
MC, LOADER = "26.4.1", "0.20.1"
FABRIC = f"fabric-loader-{LOADER}-{MC}"
REL = json.loads((HERE / "release.json").read_text(encoding="utf-8"))
SERVER = REL["server"]  # goes into the installers only, never to GitHub
PICTURE, SEALED = HERE / "private/background.png", HERE / "mod/assets/sborka/menu.bin"  # the original is never published
PRIVATE = [os.environ["USERNAME"], SERVER, "@gmail", "accesstoken"]
OWN = ("sborka-", "sueta-tela-", "zhitel-", "truba-")  # our own mods: built from the sources here, served from the repository
FREE_KEYS = ("key_key.zhitel.", "key_key.truba.")  # never forced on friends: everyone keeps the mod's own key or picks another
UA = {"User-Agent": "modpack-builder/1.0", "Content-Type": "application/json"}

# Only these settings files are shared. Deliberately left out: voxelsprout (install id),
# sodium-fingerprint (computer id), waypoints, accounts, servers other than SERVER.
CONFIGS = [
    "appleskin.json5", "dynamic_fps.json", "entityculling.json", "immediatelyfast.json", "iris.properties",
    "modmenu.json", "MouseTweaks.cfg", "nocroptrample.json", "sodium-extra-options.json", "sodium-options.json",
    "peptics_atlas.json", "shulkerboxtooltip.json5", "sorted.json",
    "jade/jade.json", "jade/sort-order.json", "jade/hide-blocks.json", "jade/hide-entities.json",
    "jade/hide-mob-effects.json",
    "sound_physics_remastered/occlusion.properties", "sound_physics_remastered/reflectivity.properties",
    "sound_physics_remastered/soundphysics.properties", "sound_physics_remastered/sound_rates.properties",
]
SHADER = ["BSL_v10.1.10.zip.txt"]
# Switched while playing, not settings of the pack: friends keep getting the value published before.
STATE = {
    "peptics_atlas.json": ["labelMode", "showStructures", "deathPoints", "zoomStep"],  # buttons on the map itself
    "sorted.json": ["searchScope"],
    "sodium-options.json": ["has_seen_donation_prompt"],
}
# Decided for the pack, whatever the game folder has at the moment.
FIXED = {"sorted.json": {"glanceInventoryShulkers": False}}  # no item on the lid of a shulker box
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


def published():
    """Files of the version that friends have now."""
    def show(path):
        return subprocess.run(["git", "-C", str(REPO), "show", f"origin/main:{path}"], capture_output=True, check=True).stdout
    path = re.search(r"^path=(\S+)", show("latest.txt").decode("utf-8"), re.M)[1]
    with zipfile.ZipFile(io.BytesIO(show(path))) as z:
        return {n: z.read(n) for n in z.namelist()}


def steady(name, data, before):
    """The settings file without what changes by itself while playing."""
    for key, value in FIXED.get(name, {}).items():
        data, n = re.subn(rb'("' + key.encode() + rb'"\s*:\s*)[^,\r\n}]+', lambda m: m[1] + json.dumps(value).encode(), data)
        if n != 1:
            sys.exit(f"{name}: {key} not found once")
    if before is None:
        return data
    for key in STATE.get(name, []):
        line = re.compile(rb'^[ \t]*"?' + key.encode() + rb'"?[ \t]*[=:].*$', re.M)
        old, new = line.findall(before), line.findall(data)
        if len(old) != 1 or len(new) != 1:
            sys.exit(f"{name}: {key} not found once")
        data = data.replace(new[0], old[0])
    if name.endswith(".json") and json.loads(data) == json.loads(before):
        return before  # only the order of lines differs
    return data


def downloads():
    files = [f for d in ("mods", "shaderpacks", "resourcepacks") for f in sorted((GAME / d).iterdir())
             if f.suffix in (".jar", ".zip") and not f.name.startswith(OWN)]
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
    rows = downloads()
    for name, file in ((f"sborka-{build_mod.VERSION}", build_mod.build(rel["repo"], OUT / "sborka.jar")),
                       (f"sueta-tela-{build_tela.VERSION}", build_tela.build(OUT / "sueta-tela.jar")),
                       (f"zhitel-{build_zhitel.VERSION}", build_zhitel.build(OUT / "zhitel.jar")),
                       (f"truba-{build_truba.VERSION}", build_truba.build(OUT / "truba.jar"))):
        jar = file.read_bytes()
        put(REPO / f"mods/{name}.zip", jar)  # the mirror refuses to serve .jar
        rows.append("\t".join([f"mods/{name}.jar", f"gh:mods/{name}.zip", str(len(jar)), hashlib.sha512(jar).hexdigest()]))
    lines = (GAME / "options.txt").read_text(encoding="utf-8").splitlines()
    pairs = dict(l.split(":", 1) for l in lines if ":" in l)
    binds = [l for l in lines if l.startswith("key_") and not l.startswith(FREE_KEYS)] + ["narratorHotkey:" + pairs["narratorHotkey"]]
    fabric = get(f"https://meta.fabricmc.net/v2/versions/loader/{MC}/{LOADER}/profile/json")
    assert json.loads(fabric)["id"] == FABRIC
    info = f"version={rel['version']}\ndate={datetime.date.today():%d.%m.%Y}\nfabric={FABRIC}\n" + "".join(f"change={c}\n" for c in rel["changes"])

    entries = [("info.txt", info), ("files.tsv", "\n".join(rows) + "\n"), ("binds.txt", "\n".join(binds) + "\n"),
               ("graphics.txt", "\n".join(f"{k}:{pairs[k]}" for k in GRAPHICS) + "\n"),
               ("version.txt", pairs["version"]), ("fabric.json", fabric)]
    last = published()
    for c in CONFIGS:
        data = (GAME / "config" / c).read_bytes()
        if c == "jade/jade.json":
            j = json.loads(data)
            j["history"]["usersHash"] = []
            data = json.dumps(j, ensure_ascii=False, indent=2).encode("utf-8")
        if c.endswith(".properties"):
            data = undated(data)
        entries.append(("overrides/config/" + c, steady(c, data, last.get("overrides/config/" + c))))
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
    names = ["pack.zip", "server.txt", "repo.txt", "sborka.jar", "sueta-tela.jar", "zhitel.jar", "truba.jar"]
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
                     ("sborka.jar", OUT / "sborka.jar"), ("sueta-tela.jar", OUT / "sueta-tela.jar"),
                     ("zhitel.jar", OUT / "zhitel.jar"), ("truba.jar", OUT / "truba.jar"), ("setup.pl", HERE / "mac/setup.pl")):
            i = tarfile.TarInfo(n)
            i.size, i.mode = p.stat().st_size, 0o644
            t.addfile(i, io.BytesIO(p.read_bytes()))
    script = (HERE / "mac/install.sh").read_text(encoding="utf-8").replace("@REPO@", repo)
    assert script.endswith("__PAYLOAD__\n") and "\r" not in script
    MAC.write_bytes(script.encode("utf-8") + base64.encodebytes(buf.getvalue()))
    print(f"{MAC.name}: {MAC.stat().st_size // 1024} KB")


def seal_picture():
    """Encrypts the menu picture again only when the picture or the server has changed."""
    mark, now = HERE / "private/sealed.txt", hashlib.sha256(PICTURE.read_bytes() + SERVER.encode()).hexdigest()
    if SEALED.exists() and mark.exists() and mark.read_text() == now:
        return
    subprocess.run([str(build_mod.BIN / "java.exe"), str(HERE / "Seal.java"), str(PICTURE), SERVER, str(SEALED)], check=True)
    mark.write_text(now)
    print("menu picture encrypted")


def check_picture_hidden():
    """The original picture must not be in the public folder, not even inside an archive."""
    piece = PICTURE.read_bytes()[100_000:100_064]
    for f in REPO.rglob("*"):
        if not f.is_file() or ".git" in f.parts:
            continue
        parts = [f.read_bytes()]
        if zipfile.is_zipfile(f):
            with zipfile.ZipFile(f) as z:
                parts += [z.read(n) for n in z.namelist()]
        if any(piece in p for p in parts):
            sys.exit(f"the original menu picture is inside {f}")


def publish_sources():
    put(REPO / "README.md", (HERE / "README-github.md").read_bytes())
    files = [HERE / n for n in ("pack.py", "build_mod.py", "diffpack.py", "nbt.py", "Logo.java", "Seal.java", "Installer.cs", "app.manifest", "README-github.md")]
    files += [p for d in ("mac", "mod", "sueta-tela", "zhitel", "truba") for p in (HERE / d).rglob("*") if p.is_file() and "__pycache__" not in p.parts]
    for f in files:
        put(REPO / "source" / f.relative_to(HERE), f.read_bytes())
    for f in list((REPO / "source").rglob("*")):  # this folder is only a copy: what is gone here goes there too
        if f.is_file() and HERE / f.relative_to(REPO / "source") not in files:
            f.unlink()
    for f in REPO.rglob("*"):
        if f.is_file() and ".git" not in f.parts and any(w.lower().encode() in f.read_bytes().lower() for w in (os.environ["USERNAME"], SERVER)):
            sys.exit(f"personal data found in {f}")


def main():
    rel = REL
    seal_picture()
    OUT.mkdir(exist_ok=True)
    pack = build_pack(rel)
    put(OUT / "pack.zip", pack)
    put(OUT / "repo.txt", rel["repo"])
    mine = nbt.read((GAME / "servers.dat").read_bytes())["servers"]
    put(OUT / "server.txt", next(x["name"] for x in mine if x["ip"] == SERVER) + "\t" + SERVER)
    build_exe()
    build_mac(rel["repo"])
    publish_sources()
    check_picture_hidden()


if __name__ == "__main__":
    main()
