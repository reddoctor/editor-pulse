#!/bin/bash
set -eu
out=${1:?Usage: bash native/build-windows.sh OUTPUT_EXE}
src="$(dirname "$0")/PulseAudioWin.c"
mkdir -p "$(dirname "$out")"
testbin=$(mktemp "${TMPDIR:-/tmp}/pulse-dsp.XXXXXX")
trap 'rm -f "$testbin"' EXIT
cc -O2 -Wall -Wextra "$src" -lm -o "$testbin"
"$testbin" --self-test
zig cc -target x86_64-windows-gnu -O2 -Wall -Wextra -s "$src" -lole32 -o "$out"
