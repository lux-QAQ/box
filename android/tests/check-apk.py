"""Validate a signed APK with Android SDK Build Tools on PATH. No device required."""

import hashlib
import json
from pathlib import Path
import re
import struct
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ABI = "arm64-v8a"
PREFIX = f"assets/runtime/{ABI}/"


def check_elf(stream, name):
    # ELF64 little-endian AArch64. Check every loadable segment, including PIEs.
    header = stream.read(64)
    if header[:6] != b"\x7fELF\x02\x01" or header[18:20] != b"\xb7\0":
        sys.exit(f"Invalid arm64 ELF: {name}")
    offset = struct.unpack_from("<Q", header, 32)[0]
    size, count = struct.unpack_from("<HH", header, 54)
    stream.seek(offset)
    loads = 0
    for _ in range(count):
        entry = stream.read(size)
        if struct.unpack_from("<I", entry)[0] == 1:
            loads += 1
            if struct.unpack_from("<Q", entry, 48)[0] < 16384:
                sys.exit(f"ELF segment not 16 KiB aligned: {name}")
    if not loads:
        sys.exit(f"Missing loadable segments: {name}")


def check(apk):
    subprocess.run(["apksigner", "verify", "--print-certs", apk], check=True)
    manifest = subprocess.check_output(
        ["aapt", "dump", "xmltree", apk, "AndroidManifest.xml"], text=True
    )
    if not re.search(r"android:extractNativeLibs.*\)0x0+\s*$", manifest, re.M):
        sys.exit("APK must disable native library extraction")
    subprocess.run(["zipalign", "-c", "-P", "16", "4", apk], check=True)

    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        if len(set(names)) != len(names):
            sys.exit("Duplicate APK entries")
        for info in archive.infolist():
            name = info.filename
            if name.startswith("lib/"):
                if (
                    not name.startswith(f"lib/{ABI}/")
                    or name.endswith(("/libirisctl.so", "/libmihomo.so"))
                    or info.compress_type != zipfile.ZIP_STORED
                ):
                    sys.exit(f"Unexpected or compressed JNI library: {name}")
                with archive.open(info) as lib:
                    check_elf(lib, name)
        lock = json.loads((ROOT / "mihomo.json").read_text())
        ctl = ROOT / "app/src/main" / PREFIX / "irisctl"
        expected = {
            "irisctl": hashlib.sha256(ctl.read_bytes()).hexdigest(),
            "mihomo": lock["android_sha256"],
        }
        for name, digest in expected.items():
            with archive.open(PREFIX + name) as binary:
                check_elf(binary, name)
                binary.seek(0)
                if hashlib.file_digest(binary, "sha256").hexdigest() != digest:
                    sys.exit(f"Runtime digest mismatch: {name}")
    print("APK checks passed: signature, manifest, JNI layout, ELF alignment, runtime hashes")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 tests/check-apk.py PATH_TO_SIGNED_APK")
    check(sys.argv[1])
