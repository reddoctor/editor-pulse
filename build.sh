#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
idea=${IDEA_HOME:-"$HOME/Applications/IntelliJ IDEA.app/Contents"}
if [[ -d "$idea/Contents" ]]; then idea="$idea/Contents"; fi
jbr="$idea/jbr/Contents/Home/bin"
if [[ ! -x "$jbr/javac" ]]; then
    echo 'Set IDEA_HOME to your IntelliJ IDEA 2026.3.app directory.' >&2
    exit 1
fi
mkdir -p build dist
stage=$(mktemp -d "$PWD/build/stage.XXXXXX")
trap 'rm -rf "$stage"' EXIT
plugin="$stage/EditorPulse"
mkdir -p "$plugin/lib" "$stage/classes" "$stage/tests"
"$jbr/javac" -encoding UTF-8 -proc:none -cp "$idea/lib/*" -d "$stage/classes" src/main/java/dev/editorpulse/*.java
cp -R src/main/resources/META-INF "$stage/classes/"
(cd "$stage/classes" && zip -q -r "$plugin/lib/EditorPulse.jar" META-INF dev)
bash native/build.sh "$plugin/bin/PulseAudio"
"$plugin/bin/PulseAudio" --self-test
bash native/build-windows.sh "$plugin/bin/PulseAudio.exe"
"$jbr/javac" -encoding UTF-8 -proc:none -cp "$plugin/lib/EditorPulse.jar:$idea/lib/*" -d "$stage/tests" src/test/java/dev/editorpulse/*.java
"$jbr/java" -ea -Djava.awt.headless=true -cp "$stage/tests:$plugin/lib/EditorPulse.jar:$idea/lib/*" dev.editorpulse.SpectrumTest
(cd "$stage" && zip -q -r EditorPulse.zip EditorPulse)
mv "$stage/EditorPulse.zip" dist/EditorPulse.zip
echo "Built $PWD/dist/EditorPulse.zip"
