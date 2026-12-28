#!/usr/bin/env bash
# Build the Bear Client app locally (Linux / macOS). Needs a full JDK 17+ (javac, jar, jpackage) and Python + pillow.
# Usage: BearClient/app/build.sh path/to/bearclient.jar
set -euo pipefail
JAR="${1:?usage: app/build.sh path/to/bearclient.jar}"
cd "$(dirname "$0")"
python3 ../tools/gen_assets.py .
rm -rf build && mkdir -p build/classes build/lib build/dist
cp "$JAR" resources/bearclient.jar
javac --release 17 -d build/classes $(find src -name '*.java')
cp resources/* build/classes/
jar --create --file build/lib/launcher.jar --main-class dev.bearclient.launcher.BearLauncher -C build/classes .
ICON=icons/bear.png; [ "$(uname)" = "Darwin" ] && ICON=icons/bear.icns
jpackage --type app-image --name "Bear Client" --input build/lib --main-jar launcher.jar \
  --main-class dev.bearclient.launcher.BearLauncher --icon "$ICON" --app-version 1.0.0 \
  --add-modules java.base,java.desktop,java.logging,java.net.http,java.naming,java.prefs --dest build/dist
echo "Done: $(pwd)/build/dist"
