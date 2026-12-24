"""Builds the villager goods mod:  python zhitel/build.py   (pack.py does it by itself)"""
import importlib.util, json, shutil
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("tela_build", HERE.parent / "sueta-tela/build.py")
tela = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tela)

VERSION = json.loads((HERE / "fabric.mod.json").read_text(encoding="utf-8"))["version"]
FILES = ["fabric.mod.json", "zhitel.mixins.json", "assets/zhitel/lang/ru_ru.json", "assets/zhitel/lang/en_us.json"]


def build(out):
    work = HERE.parent / "build/zhitel"
    shutil.rmtree(work, ignore_errors=True)
    (work / "classes").mkdir(parents=True)
    tela.compile_java(sorted((HERE / "src").rglob("*.java")), work / "classes", [], work)
    tela.pack(out, HERE, work / "classes", FILES)
    return out


if __name__ == "__main__":
    print(build(HERE.parent / f"build/zhitel-{VERSION}.jar"))
