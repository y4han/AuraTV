#!/bin/bash
set -euo pipefail
testdir="$(cd "$(dirname "$0")" && pwd)/weather"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$testdir"/{android/{content,os,util},org/json}/*.java "$testdir"/WeatherCheck.java app/src/io/github/aura/tvlauncher/WeatherRepository.java
java -ea -cp "$out" io.github.aura.tvlauncher.WeatherCheck "$@"
