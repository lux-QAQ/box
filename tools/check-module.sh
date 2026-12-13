#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for f in box/scripts/* box/settings.ini action.sh uninstall.sh box_service.sh customize.sh META-INF/com/google/android/update-binary; do
    mksh -n "$f"
done
bash -n .github/tests/mihomo-dns.sh
sh -n build.sh
bash .github/tests/mihomo-dns.sh
sh build.sh
python3 - <<'PY'
import json
import zipfile
from pathlib import Path
meta = json.loads(Path("update.json").read_text())
props = dict(line.split("=", 1) for line in Path("module.prop").read_text().splitlines() if "=" in line)
for field in ["version", "versionCode"]:
    assert props[field] == str(meta[field]), field
version = props["version"]
name = f"box-{version}.zip"
assert meta["zipUrl"] == f"https://github.com/lux-QAQ/box/releases/download/module-v{version}/{name}"
assert props["updateJson"] == "https://raw.githubusercontent.com/lux-QAQ/box/master/update.json"
with zipfile.ZipFile(name) as z:
    assert z.testzip() is None
    assert "box/scripts/box.dns" in z.namelist()
    assert z.read("module.prop") == Path("module.prop").read_bytes()
    assert all(f.startswith(("box/", "META-INF/", "webroot/")) or f in {
        "action.sh", "box_service.sh", "customize.sh", "module.prop", "uninstall.sh"
    } for f in z.namelist())
    print(f"{name}: {len(z.namelist())} files verified")
PY
