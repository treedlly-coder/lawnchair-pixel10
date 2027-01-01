#!/usr/bin/env bash
# Maintainer tool only. Android builds use the checked-in opaque PNGs.
set -euo pipefail
cd "$(dirname "$0")"
for f in *.svg; do
    inkscape "$f" -w 384 -h 384 --export-png-color-mode=RGB_8 -o "../../lawnchair/res/drawable-nodpi/p10_v3_${f%.svg}.png"
done
