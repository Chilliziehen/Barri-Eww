#!/usr/bin/env python3
"""Run the Java naming verification owned by the Core build.

The analysis itself is implemented with the JDK compiler Tree API in
``Core/src/namingCheck/java/BarriEww/Core/Tools/NamingConventionVerifier.java``.
This script is the stable cross-module entry point described by the build plan:
it organizes the call, forwards the working directory and returns the tool's
exit code unchanged so CI can depend on it.
"""

from __future__ import annotations

import argparse
import pathlib
import subprocess
import sys

REPOSITORY_ROOT = pathlib.Path(__file__).resolve().parents[2]


def main(arguments: list[str]) -> int:
    """Invoke the Gradle naming task and return its exit code."""
    parser = argparse.ArgumentParser(description="Verify Core/Mod Java naming rules")
    parser.add_argument(
        "--module",
        choices=("core", "mod"),
        default="core",
        help="Gradle project that owns the verifier")
    parsed_arguments = parser.parse_args(arguments)

    gradle_directory = REPOSITORY_ROOT / parsed_arguments.module.capitalize()
    gradle_wrapper = gradle_directory / ("gradlew" if sys.platform != "win32" else "gradlew.bat")
    if not gradle_wrapper.is_file():
        print(f"error: Gradle wrapper is missing: {gradle_wrapper}", file=sys.stderr)
        return 2
    if parsed_arguments.module != "core":
        print("error: only the Core project owns the Java naming verifier", file=sys.stderr)
        return 2

    completed_process = subprocess.run(
        [str(gradle_wrapper), "-p", str(gradle_directory), "verifyNaming", "--console=plain"],
        cwd=REPOSITORY_ROOT,
        check=False,
    )
    return completed_process.returncode


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
