#!/bin/bash
set -euo pipefail
v="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" "$v"/catalog/android/content/{,pm/}*.java "$v/catalog/CatalogCheck.java" app/src/io/github/aura/tvlauncher/AppCatalog.java
java -ea -cp "$out" io.github.aura.tvlauncher.CatalogCheck
