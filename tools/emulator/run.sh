#!/usr/bin/env bash
# Installs the example app (debug) on a running emulator and drives it from a head unit on the host through
# `adb reverse`: lifecycle (launch, touches, link loss, background, rotation, force stop) and screen capture with
# consent denied and granted. Run inside an emulator session with the example built:
#   ./gradlew :engine:jar :example:assembleDebug && tools/emulator/run.sh
# EXAMPLE_VARIANT=release runs the R8-minified release build instead.
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd -P)
cd "$root"
scratch=$(mktemp -d)
trap 'rm -rf -- "$scratch"' EXIT
engine=$(ls CarLife-Phone-Lib/build/libs/engine-*.jar | grep -v sources | head -1)
adb wait-for-device
variant=${EXAMPLE_VARIANT:-debug} # release: the R8-minified build
adb install -r "example/build/outputs/apk/$variant/example-$variant.apk"
echo "Example app: $variant build"
kotlinc -jvm-target 17 -cp "$engine" tools/emulator/EmulatorTest.kt -d "$scratch/emulator-test.jar"
status=0
timeout 600s kotlin -cp "$scratch/emulator-test.jar:$engine" EmulatorTestKt || status=$?
if (( status == 0 )) && [[ -n ${CARLIFE_HU_AUTH_KEY:-} ]]; then
 # The key injected at build time was installed with HuAuth.configure when the app started (its value is never logged).
 adb logcat -d -v brief | grep -q 'CarLifeExample.*authentication key installed' || { echo "the injected key was not installed"; status=1; }
 (( status )) || echo "Authentication key: injected at build time and installed at start"
fi
if (( status )); then
 echo "Emulator test FAILED; app log:"
 adb logcat -d -v brief | grep -E 'CarLifeExample|AndroidRuntime' | tail -80 || true
 echo "Media and error log:"
 adb logcat -d -v brief | grep -E '^[EF]/|MediaCodec|CCodec|ACodec|OMX|Codec2|MediaProjection' | tail -120 || true
 exit "$status"
fi
