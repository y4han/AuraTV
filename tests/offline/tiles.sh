#!/bin/bash
set -euo pipefail
v="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$v"/tiles/android/{os,content,view}/*.java "$v/weather/android/os/Looper.java" "$v/tiles/TileCheck.java" app/src/io/github/aura/tvlauncher/{AppTile,TileLoader,AppPages}.java
java -ea -cp "$out" io.github.aura.tvlauncher.TileCheck
