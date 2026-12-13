#!/usr/bin/env python3
"""Read-only upstream report. --pin-mihomo explicitly updates one tested input lock."""
import argparse
import gzip
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / "android/mihomo.json"
BASE = ROOT / "tools/upstreams.json"


def api(path):
    return json.loads(subprocess.check_output(["gh", "api", "repos/" + path]))


def check():
    for repo, base in json.loads(BASE.read_text()).items():
        head = api(f"{repo}/commits/{base['branch']}")["sha"]
        old = base["commit"]
        if old == head:
            print(f"{repo}  {head[:12]}  OK")
        else:
            print(f"{repo}  review https://github.com/{repo}/compare/{old}...{head}")
    release = api("MetaCubeX/mihomo/releases/latest")
    old = json.loads(LOCK.read_text())["tag"]
    print(f"Mihomo  {old}  " + ("OK" if old == release["tag_name"] else release["html_url"]))


def download_version(tag):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise SystemExit("Expected a stable vX.Y.Z tag")
    release = api("MetaCubeX/mihomo/releases/tags/" + tag)
    if release["draft"] or release["prerelease"] or release["tag_name"] != tag:
        raise SystemExit("Expected a published stable release")
    pins = {"tag": tag}
    for name, key in [("android-arm64-v8", "android"), ("linux-amd64-compatible", "linux")]:
        filename = f"mihomo-{name}-{tag}.gz"
        asset = next(a for a in release["assets"] if a["name"] == filename)
        url = f"https://github.com/MetaCubeX/mihomo/releases/download/{tag}/{filename}"
        with urllib.request.urlopen(url, timeout=90) as response:
            data = response.read()
        digest = hashlib.sha256(data).hexdigest()
        if asset.get("digest") != "sha256:" + digest or len(data) != asset["size"]:
            raise SystemExit(f"Invalid asset: {filename}")
        pins[key + "_gz_sha256"] = digest
        if key == "android":
            pins["android_sha256"] = hashlib.sha256(gzip.decompress(data)).hexdigest()
    with tempfile.NamedTemporaryFile("w", dir=LOCK.parent, delete=False) as tmp:
        tmp.write(json.dumps(pins, indent=2) + "\n")
    Path(tmp.name).replace(LOCK)
    print("Verified both assets. Review android/mihomo.json and run prepare.py and both test suites.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--pin-mihomo", metavar="vX.Y.Z")
    args = parser.parse_args()
    if args.pin_mihomo:
        download_version(args.pin_mihomo)
    else:
        check()
