"""Test the drawer haptics and battery-saver observer without an Android device."""

from pathlib import Path
import os
import runpy
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parents[2] / "lawnchair/src/app/lawnchair/util"


def main():
    kotlin_tools = runpy.run_path(str(HERE.parent / "search/run.py"))["kotlin_tools"]
    compiler, stdlib = kotlin_tools()
    with tempfile.TemporaryDirectory(prefix="pixel-feedback-") as output:
        subprocess.run([
            *compiler, "-no-stdlib", "-no-reflect", "-cp", stdlib, "-d", output,
            SOURCE / "PixelHaptics.kt", SOURCE / "PowerSaver.kt",
            HERE / "PixelFeedbackTest.kt", *sorted((HERE / "fixtures").glob("*.kt")),
        ], check=True)
        classpath = os.pathsep.join((output, str(stdlib)))
        subprocess.run([
            "java", "-ea", "-cp", classpath, "app.lawnchair.util.PixelFeedbackTestKt",
        ], check=True)


if __name__ == "__main__":
    main()
