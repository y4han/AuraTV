#!/bin/bash
set -euo pipefail
v="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$v/weather/android/content/SharedPreferences.java" "$v/catalog/OrderCheck.java" app/src/io/github/aura/tvlauncher/DockPreferences.java
java -ea -cp "$out" io.github.aura.tvlauncher.OrderCheck
