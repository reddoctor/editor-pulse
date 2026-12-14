#!/bin/bash
set -eu
out=${1:?Usage: bash native/build.sh OUTPUT}
src=$(dirname "$0")
mkdir -p "$(dirname "$out")"
xcrun clang -O2 -Wall -Wextra -fobjc-arc -arch x86_64 -arch arm64 -mmacosx-version-min=14.2 \
    -framework Foundation -framework CoreAudio -framework Accelerate \
    -Xlinker -sectcreate -Xlinker __TEXT -Xlinker __info_plist -Xlinker "$src/Info.plist" \
    "$src/PulseAudio.m" -o "$out"
codesign --force --sign - --identifier dev.pulse.audio "$out"
