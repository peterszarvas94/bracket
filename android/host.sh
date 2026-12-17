#!/bin/bash
# Build the examples as standalone apps using only published artifacts.
set -euo pipefail
cd "$(dirname "$0")/.."
host=$(mktemp -d)
trap 'rm -rf "$host"' EXIT
cp examples/host/*.gradle.kts android/gradle.properties "$host/"
mkdir -p "$host/src/main/java"
case "${1:-}" in
    offline)
        name=reading
        cp -R android/offline/src "$host/"
        mkdir -p "$host/src/main/assets"
        cp -R examples/offline/{reading.hxml,covers} "$host/src/main/assets/"
        ;;
    plain)
        name=club
        cp -R android/plain/src "$host/"
        mkdir -p "$host/src/main/java/demo/fields"
        cp examples/fields/DateField.kt "$host/src/main/java/demo/fields/"
        ;;
    live)
        name=live
        cp examples/live/AndroidManifest.xml "$host/src/main/"
        cp examples/live/Live.kt "$host/src/main/java/"
        cp -R android/plain/src/debug "$host/src/"
        ;;
    *) echo "Usage: bash android/host.sh offline|plain|live" >&2; exit 2 ;;
esac
gradle -p "$host" -Pexample="$name" -PbracketRepository="$PWD/android/build/repository" \
    -PbracketVersion="${BRACKET_VERSION:-$(cat VERSION)}" assembleDebug dependencies \
    --configuration debugRuntimeClasspath > "$host/build.log" || { tail -60 "$host/build.log"; exit 1; }
grep 'dev.bracket:' "$host/build.log"
cp "$host/build/outputs/apk/debug/Reader-debug.apk" "android/build/$name.apk"
