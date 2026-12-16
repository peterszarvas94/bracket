#!/bin/bash
# Build a standalone iOS simulator app with SwiftPM, outside the Bracket checkout.
set -euo pipefail
cd "$(dirname "$0")/.."
case "${1:-}" in
    offline) name=Reading; products="Bracket" ;;
    kyoto) name=Kyoto; products="Bracket" ;;
    plain) name=Club; products="Bracket BracketRuntime BracketControls" ;;
    catalog) name=Catalog; products="Bracket BracketRuntime BracketControls BracketRichText" ;;
    live) name=Live; products="BracketRuntime BracketDatastar" ;;
    session) name=Sessions; products="Bracket BracketRuntime BracketDatastar" ;;
    *) echo "Usage: bash ios/host.sh offline|kyoto|plain|catalog|live|session" >&2; exit 2 ;;
esac
host=$(mktemp -d)
trap 'rm -rf "$host"' EXIT
mkdir -p "$host/Sources/$name"
cp "examples/$1/"*.swift "$host/Sources/$name/"
if [[ $1 == plain || $1 == session ]]; then cp examples/fields/*.swift "$host/Sources/$name/"; fi
if [[ $1 == session ]]; then cp ios/BandcashTheme.swift "$host/Sources/$name/"; fi
export BRACKET_ROOT="$PWD" HOST_NAME="$name" HOST_PRODUCTS="$products"
cp ios/Host.swift "$host/Package.swift"
sdk=$(xcrun --sdk iphonesimulator --show-sdk-path)
# Pass the SDK to the Swift link step too. Otherwise the linker can stamp
# the deployment target (17.0) as the SDK and opt into legacy UIKit styling.
version=$(xcrun --sdk iphonesimulator --show-sdk-version)
args=(--package-path "$host" --triple arm64-apple-ios17.0-simulator --sdk "$sdk"
    -Xlinker -platform_version -Xlinker ios-simulator -Xlinker 17.0 -Xlinker "$version")
swift build "${args[@]}" --product "$name"
bin=$(swift build "${args[@]}" --show-bin-path)
app="ios/build/$name.app"
mkdir -p "$app"
cp "$bin/$name" "$app/"
cp ios/Info.plist "$app/"
if [[ $1 == offline ]]; then cp -R examples/offline/{reading.hxml,covers} "$app/"; fi
if [[ $1 == kyoto ]]; then cp -R examples/kyoto/{kyoto.hxml,photos} "$app/"; fi
if [[ $1 == catalog ]]; then cp examples/catalog/assets/* "$app/"; fi
id=$(echo "$name" | tr '[:upper:]' '[:lower:]')
plutil -replace CFBundleIdentifier -string "demo.$id" "$app/Info.plist"
for key in CFBundleName CFBundleDisplayName CFBundleExecutable; do
    plutil -replace "$key" -string "$name" "$app/Info.plist"
done
codesign --force --sign - "$app"
