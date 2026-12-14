#!/usr/bin/env bash
# JVM, Mihomo config validation and Rust only. Never starts a forwarding service.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
export IRIS_TEST_DIR
IRIS_TEST_DIR=$(mktemp -d)
trap 'rm -r -- "$IRIS_TEST_DIR"' EXIT
javac -encoding UTF-8 -cp libs/snakeyaml.jar -d "$IRIS_TEST_DIR" app/src/main/java/dev/iris/box/Profiles.java tests/ProfilesTest.java
java -cp "$IRIS_TEST_DIR:libs/snakeyaml.jar" dev.iris.box.ProfilesTest "${1:-tests/fixture.yaml}" "$IRIS_TEST_DIR"
for mode in tproxy tun; do
    home="$IRIS_TEST_DIR/$mode/mihomo"
    mkdir -p "$home"
    mv "$IRIS_TEST_DIR/$mode.yaml" "$home/config.yaml"
    mihomo -t -d "$home" -f "$home/config.yaml"
    mihomo -t -d "$home" -f "$IRIS_TEST_DIR/$mode-custom.yaml"
done
cd runtime
cargo test --locked -- --include-ignored
