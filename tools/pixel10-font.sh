#!/usr/bin/env bash
# Run once before Gradle on a clean checkout. PixelChair never downloads fonts at runtime.
set -euo pipefail
cd "$(dirname "$0")/.."
target=lawnchair/res/font/sarasa_ui_sc.ttf
font_hash=d353d39e948f6f826a9db6cf86ee93a68c435fc7133c33fbf29ff9d0e2edd2c0
verify() { printf '%s  %s\n' "$1" "$2" | sha256sum -c -; }
if [[ -f "$target" ]]; then
    verify "$font_hash" "$target"
    exit 0
fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL --retry 3 -o "$tmp/ui.7z" https://github.com/be5invis/Sarasa-Gothic/releases/download/v1.0.44/SarasaUiSC-TTF-1.0.44.7z
verify 690fcaa6f872fcde520268c307cca6c37993223fadf6c9ff128bdb74c1fc92d2 "$tmp/ui.7z"
7z e -so -r "$tmp/ui.7z" 'SarasaUiSC-Regular.ttf' > "$tmp/font.ttf"
verify "$font_hash" "$tmp/font.ttf"
mkdir -p "$(dirname "$target")"
mv "$tmp/font.ttf" "$target"
