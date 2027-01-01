#!/bin/bash
set -euo pipefail
unset PYTHONOPTIMIZE
v="$(cd "$(dirname "$0")" && pwd)"
bash "$v/order.sh"
bash "$v/catalog.sh"
python3 "$v/refresh.py"
python3 "$v/ui.py"
bash "$v/tiles.sh"
python3 "$v/picker.py"
bash "$v/weather.sh" all
python3 "$v/audio.py"
python3 "$v/lifecycle.py"
python3 "$v/boot.py"
