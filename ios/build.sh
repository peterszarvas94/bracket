#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
app=ios/build/Bandcash.app
out=ios/build/modules
mkdir -p "$app" "$out"
cp ios/Info.plist "$app/"
swift package describe >/dev/null
swift=(xcrun --sdk iphonesimulator swiftc -parse-as-library -swift-version 5
    -sdk "$(xcrun --sdk iphonesimulator --show-sdk-path)"
    -target arm64-apple-ios17.0-simulator -I "$out")
modules=(Bracket)
sources=(ios/Bandcash.swift ios/BandcashTheme.swift ios/ExpenseForm.swift ios/Expenses.swift)
if [[ ${EXAMPLE:-} == plain ]]; then
    sources=(examples/plain/Club.swift examples/fields/DateField.swift)
    modules+=(BracketRuntime BracketControls)
    plutil -replace CFBundleDisplayName -string "Book club" "$app/Info.plist"
    plutil -replace CFBundleIdentifier -string demo.club "$app/Info.plist"
elif [[ ${EXAMPLE:-} == offline ]]; then
    sources=(examples/offline/Reading.swift)
    cp -R examples/offline/{reading.hxml,covers} "$app/"
    plutil -replace CFBundleDisplayName -string Reading "$app/Info.plist"
    plutil -replace CFBundleIdentifier -string demo.reading "$app/Info.plist"
else
    modules+=(BracketRuntime BracketDatastar)
fi
objects=()
for module in "${modules[@]}"; do
    "${swift[@]}" -module-name "$module" -emit-module -emit-module-path "$out/$module.swiftmodule" \
        -whole-module-optimization -emit-object Sources/"$module"/*.swift -o "$out/$module.o"
    objects+=("$out/$module.o")
done
"${swift[@]}" "${sources[@]}" "${objects[@]}" -o "$app/Bandcash"
codesign --force --sign - "$app"
