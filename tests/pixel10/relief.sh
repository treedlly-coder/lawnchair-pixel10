#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac -d "$tmp" platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/IconRelief.java tests/pixel10/IconReliefTest.java
java -ea -cp "$tmp" com.android.launcher3.icons.IconReliefTest lawnchair/res/drawable-nodpi/p10_v3_*.png
