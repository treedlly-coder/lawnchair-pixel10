"""Run python3 tests/pixel10/wallpaper/run.py with the project's JDK and Kotlin tools.

The real HomeBackdrop, wallpaper stream and cadence run against deterministic Android stand-ins.
The test controls both message queues, display ticks and capture replies. It does
not require an emulator, network, Shizuku, a live wallpaper or a running launcher.
"""

from pathlib import Path
import os
import runpy
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parents[2] / "lawnchair/src/app/lawnchair/theme/blur"


def main():
    kotlin_tools = runpy.run_path(str(HERE.parent / "search/run.py"))["kotlin_tools"]
    compiler, stdlib = kotlin_tools()
    with tempfile.TemporaryDirectory(prefix="pixel-wallpaper-") as output:
        subprocess.run([
            *compiler, "-no-stdlib", "-no-reflect", "-cp", stdlib, "-d", output,
            SOURCE.parents[1] / "util/PixelHaptics.kt",
            SOURCE / "LiveWallpaperStream.kt", SOURCE / "WallpaperCadence.kt", SOURCE / "HomeBackdrop.kt",
            HERE / "StreamTest.kt", *sorted((HERE / "fixtures").glob("*.kt")),
        ], check=True)
        classpath = os.pathsep.join((output, str(stdlib)))
        subprocess.run([
            "java", "-ea", "-cp", classpath, "app.lawnchair.theme.blur.StreamTestKt",
        ], check=True)


if __name__ == "__main__":
    main()
