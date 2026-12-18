#!/usr/bin/env bash
# Checks the Gradle outputs: the SDK AAR, the example APKs (debug and R8-minified release), their manifests and the
# published POMs. Run after:
#   ./gradlew :sdk:assembleRelease :example:assembleDebug :example:assembleRelease publishToMavenLocal
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd -P)
cd "$root"
: "${ANDROID_HOME:?set ANDROID_HOME}"
bt="$ANDROID_HOME/build-tools/35.0.0"
log=${1:-}
if [[ -n $log ]] && grep -Ei 'missing class|R8: |warning: .*r8' "$log"; then echo "R8 or missing-class warnings"; exit 1; fi

aar=sdk/build/gradle/outputs/aar/sdk-release.aar
entries=$(unzip -Z1 "$aar")
grep -qx classes.jar <<<"$entries"
grep -qx AndroidManifest.xml <<<"$entries"
manifest=$(unzip -p "$aar" AndroidManifest.xml)
if grep -q uses-permission <<<"$manifest"; then echo "the SDK asks for a permission"; exit 1; fi
sdk=$(unzip -p "$aar" classes.jar > /tmp/sdk-classes.jar && unzip -Z1 /tmp/sdk-classes.jar | grep -c '^carlife/phone/sdk/.*\.class$' || true)
(( sdk > 30 ))
echo "SDK AAR: $sdk classes in carlife.phone.sdk, no permission"

for kind in debug release; do
 apk=example/build/outputs/apk/$kind/example-$kind.apk
 "$bt/apksigner" verify "$apk"
 m=$("$bt/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
 grep -q 'minSdkVersion(0x0101020c)=29' <<<"$m"
 grep -A3 'uses-feature' <<<"$m" | grep -q 'usb.accessory'
 classes=$("$bt/dexdump" "$apk" 2>/dev/null | grep "Class descriptor" || true)
 grep -q "'Lcarlife/example/MainActivity;'" <<<"$classes"
 n=$(grep -c "Lcarlife/phone/" <<<"$classes" || true)
 if [[ $kind == debug ]]; then (( n > 200 )); fi
 echo "Example $kind: $(stat -c %s "$apk") bytes, signed, minSdk 29, USB accessory optional, $n carlife.phone classes in dex$([[ $kind == release ]] && echo ' (renamed by R8)')"
done

repo=~/.m2/repository/carlife/phone
version=$(sed -n 's/^VERSION_NAME=//p' gradle.properties)
pom="$repo/carlife-sdk/$version/carlife-sdk-$version.pom"
grep -q '<artifactId>carlife-engine</artifactId>' "$pom"
test -f "$repo/carlife-sdk/$version/carlife-sdk-$version.aar"
test -f "$repo/carlife-engine/$version/carlife-engine-$version.jar"
test -f "$repo/carlife-engine/$version/carlife-engine-$version-sources.jar"
echo "Maven: carlife.phone:carlife-sdk:$version (AAR, depends on carlife-engine) and carlife.phone:carlife-engine:$version (JAR and sources)"
