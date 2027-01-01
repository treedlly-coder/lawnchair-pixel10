# Quickstep on Android 17

The Pixel build uses one adapter. The retained `sixteen` namespace identifies the
upstream framework ABI. The Gradle app has a minimum and target SDK of 37.

The effective methods formerly spread across the Android 10–16 factory chain live
under `src/main/java/app/lawnchair/compatlib/sixteen`. The public interfaces keep
the operations used by Launcher3. Shell and TaskSnapshotCompat own the current
recents and snapshot paths. The obsolete view-based animation runner and legacy
snapshot conversion APIs were removed. Check `tests/pixel10/compat.py` for the
JVM service doubles. No system Recents replacement is required for normal HOME use.
