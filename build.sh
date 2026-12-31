#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RELEASE="$ROOT/release"
mkdir -p "$RELEASE"

# the list of what opens in the app, against the web client and the server when they are on this computer
if [ -d "${UG2_CLIENT:-$HOME/sources/ug2-client}" ] && [ -d "${UNDERGROUND:-$HOME/underground}" ]; then python3 "$ROOT/links/check.py"; else echo "links/links.json was not held against the site"; fi

cd "$ROOT/rain-src"
bun install
bun run build
cp "$ROOT/rain-src/dist/rain.js" "$RELEASE/celeste.js"
# the module carries it, signed: a phone without network has one at its first start
python3 "$ROOT/signed/release.py" script "$RELEASE/celeste.js" "$ROOT/signed/out/assets/script"

cd "$ROOT/CelesteXposed"
chmod +x gradlew
./gradlew assembleRelease --no-daemon --console=plain
cp "$ROOT/CelesteXposed/app/build/outputs/apk/release/app-release.apk" "$RELEASE/CelesteXposed.apk"

cd "$ROOT/CelesteManager"
chmod +x gradlew
./gradlew assembleRelease --no-daemon --console=plain
cp "$ROOT/CelesteManager/app/build/outputs/apk/release/app-release.apk" "$RELEASE/CelesteManager.apk"

echo "release artifacts:"
ls -la "$RELEASE/celeste.js" "$RELEASE/CelesteManager.apk" "$RELEASE/CelesteXposed.apk"
# signs, checks and publishes: python3 signed/release.py publish android X.Y.Z release send
python3 "$ROOT/signed/test_release.py"
