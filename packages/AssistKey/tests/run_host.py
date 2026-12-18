#!/usr/bin/env python3
"""Run the press detector on the host, without a device."""
from pathlib import Path
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
ANDROID = HERE.parents[4]
SOURCES = [HERE / "host/Main.kt", HERE.parent / "src/com/nothing/assistkey/PressDetector.kt"]

with tempfile.TemporaryDirectory(prefix="assistkey-host-") as directory:
    jar = Path(directory) / "test.jar"
    compiler = ANDROID / "external/kotlinc/bin/kotlinc"
    build = [str(compiler), *map(str, SOURCES), "-include-runtime", "-d", str(jar)]
    for command in (build, ["java", "-cp", str(jar), "MainKt"]):
        result = subprocess.run(command)
        if result.returncode:
            sys.exit(result.returncode)
