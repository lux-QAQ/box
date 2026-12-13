"""Build the Android controller and pin the runtime and local JVM test dependencies."""
from pathlib import Path
import json
import gzip
import hashlib
import os
import platform
import shutil
import subprocess
import urllib.request

ROOT = Path(__file__).resolve().parent
ABI = ROOT / "app/src/main/jniLibs/arm64-v8a"
LOCK = json.loads((ROOT / "mihomo.json").read_text())
TAG = LOCK["tag"]
CORE_URL = f"https://github.com/MetaCubeX/mihomo/releases/download/{TAG}/mihomo-android-arm64-v8-{TAG}.gz"
CORE_GZ = LOCK["android_gz_sha256"]
CORE = LOCK["android_sha256"]
YAML_URL = "https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.4/snakeyaml-2.4.jar"
YAML = "ef779af5d29a9dde8cc70ce0341f5c6f7735e23edff9685ceaa9d35359b7bb7f"


def valid(path, expected):
    if not path.is_file():
        return False
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest() == expected


def fetch(url, dest, checksum, compressed=None):
    if valid(dest, checksum):
        return
    dest.parent.mkdir(exist_ok=True, parents=True)
    temp = dest.with_suffix(".part")
    with urllib.request.urlopen(url, timeout=120) as res, temp.open("wb") as f:
        shutil.copyfileobj(res, f)
    if compressed:
        if not valid(temp, compressed):
            raise ValueError("Invalid compressed archive checksum")
        with gzip.open(temp) as src, temp.with_suffix(".raw").open("wb") as out:
            shutil.copyfileobj(src, out)
        temp.unlink()
        temp = temp.with_suffix(".raw")
    if not valid(temp, checksum):
        raise ValueError("Invalid checksum: " + dest.name)
    temp.replace(dest)


def main():
    fetch(CORE_URL, ABI / "libmihomo.so", CORE, CORE_GZ)
    fetch(YAML_URL, ROOT / "libs/snakeyaml.jar", YAML)
    env = os.environ.copy()
    if "ANDROID_NDK_HOME" in env:
        host = {"Linux": "linux-x86_64", "Darwin": "darwin-x86_64"}[platform.system()]
        ndk = Path(env["ANDROID_NDK_HOME"]) / "toolchains/llvm/prebuilt" / host / "bin"
        env["PATH"] = str(ndk) + os.pathsep + env["PATH"]
    linker = "aarch64-linux-android29-clang"
    env["CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"] = linker
    env["CC_aarch64_linux_android"] = linker
    env["AR_aarch64_linux_android"] = "llvm-ar"
    runtime = ROOT / "runtime"
    target = "aarch64-linux-android"
    subprocess.run(["cargo", "build", "--release", "--locked", "--target", target], cwd=runtime, env=env, check=True)
    shutil.copyfile(runtime / "target" / target / "release/irisctl", ABI / "libirisctl.so")


if __name__ == "__main__":
    main()
