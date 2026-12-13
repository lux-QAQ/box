#!/bin/sh
# Package only tracked module files. Local subscriptions, APKs and build files stay out.
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/^version=//p' module.prop | tr -d '\r')
case "$version" in ''|*[!a-zA-Z0-9._-]*) echo 'Invalid module version' >&2; exit 1;; esac
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
git ls-files -- META-INF box webroot module.prop action.sh box_service.sh customize.sh uninstall.sh > "$tmp/files"
for f in module.prop META-INF/com/google/android/update-binary box/scripts/box.dns box/scripts/box.service customize.sh; do
    grep -Fxq "$f" "$tmp/files" && test -f "$f" || { echo "Missing module file: $f" >&2; exit 1; }
done
zip -q -X -ll -MM "$tmp/module.zip" -@ < "$tmp/files"
unzip -tq "$tmp/module.zip"
mv "$tmp/module.zip" "box-$version.zip"
echo "box-$version.zip"
