#!/usr/bin/env python3
"""Report the rendering toolchain and Native FFM library state as structured JSON.

Only the Python standard library is used so the script runs on any host that can
build the repository. The report separates three facts that are often conflated:
a file exists, its exported symbols resolve, and the host exposes the Vulkan
capabilities the rendering paths require.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
from pathlib import Path

REQUIRED_SYMBOLS = (
    "barriEwwValidateCommandStreamModuleVersion1",
    "barriEwwCreatePresentationRuntimeVersion1",
    "barriEwwDestroyPresentationRuntimeVersion1",
    "barriEwwBeginPresentationFrameVersion1",
    "barriEwwSubmitPresentationFrameVersion1",
    "barriEwwSubmitAndPresentClearFrameVersion1",
    "barriEwwPresentClearFrameVersion1",
)


def runCommand(command: list[str]) -> tuple[int, str]:
    """Run one command and return its exit code plus combined output."""
    try:
        completedProcess = subprocess.run(
            command,
            capture_output=True,
            text=True,
            check=False,
        )
    except OSError as failure:
        return 127, str(failure)
    return completedProcess.returncode, (completedProcess.stdout + completedProcess.stderr).strip()


def inspectJavaVersion() -> dict[str, object]:
    """Report the java executable and its version string."""
    javaExecutable = shutil.which("java")
    if javaExecutable is None:
        return {"isAvailable": False, "executable": None, "version": None}
    exitCode, output = runCommand([javaExecutable, "-version"])
    versionMatch = re.search(r'version "([^"]+)"', output)
    return {
        "isAvailable": exitCode == 0,
        "executable": javaExecutable,
        "version": versionMatch.group(1) if versionMatch else None,
        "requiresJava25": True,
    }


def inspectPlatform() -> dict[str, object]:
    """Report host operating system and architecture using normalized names."""
    machineName = platform.machine().lower()
    architectureNames = {
        "x86_64": "x86_64",
        "amd64": "x86_64",
        "arm64": "aarch64",
        "aarch64": "aarch64",
    }
    systemName = platform.system().lower()
    operatingSystemNames = {
        "darwin": "macos",
        "windows": "windows",
        "linux": "linux",
    }
    return {
        "operatingSystemName": operatingSystemNames.get(systemName, systemName),
        "architectureName": architectureNames.get(machineName, machineName),
        "isSupportedHost": systemName in operatingSystemNames
        and machineName in architectureNames,
    }


def inspectNativeLibrary(libraryPath: Path | None) -> dict[str, object]:
    """Report library presence, digest and exported Version 1 symbols."""
    if libraryPath is None:
        return {"isRequested": False, "isPresent": False}
    resolvedPath = libraryPath.expanduser().resolve()
    report: dict[str, object] = {
        "isRequested": True,
        "path": str(resolvedPath),
        "isPresent": resolvedPath.is_file(),
    }
    if not resolvedPath.is_file():
        return report
    digest = hashlib.sha256(resolvedPath.read_bytes()).hexdigest()
    report["sha256"] = digest
    exportedSymbols = collectExportedSymbols(resolvedPath)
    report["exportedSymbols"] = sorted(exportedSymbols)
    report["missingSymbols"] = sorted(set(REQUIRED_SYMBOLS) - exportedSymbols)
    return report


def collectExportedSymbols(libraryPath: Path) -> set[str]:
    """Collect exported symbol names on the current host, or an empty set."""
    systemName = platform.system().lower()
    if systemName == "windows":
        return set()
    command = ["nm", "-gU", str(libraryPath)] if systemName == "darwin" else [
        "nm", "-D", str(libraryPath)]
    exitCode, output = runCommand(command)
    if exitCode != 0:
        return set()
    symbols: set[str] = set()
    for line in output.splitlines():
        for symbol in REQUIRED_SYMBOLS:
            if symbol in line:
                symbols.add(symbol)
    return symbols


def inspectCapabilities() -> dict[str, object]:
    """Report the Vulkan capability probe result without claiming unqueried features."""
    vulkanInfoExecutable = shutil.which("vulkaninfo")
    if vulkanInfoExecutable is None:
        return {
            "isProbeAvailable": False,
            "reason": "vulkaninfo is not on PATH; capabilities are unverified",
        }
    exitCode, output = runCommand([vulkanInfoExecutable, "--summary"])
    apiVersionMatch = re.search(r"apiVersion\s*=\s*([0-9.]+)", output)
    driverNameMatch = re.search(r"driverName\s*=\s*([^\n]+)", output)
    return {
        "isProbeAvailable": exitCode == 0,
        "apiVersion": apiVersionMatch.group(1) if apiVersionMatch else None,
        "driverName": driverNameMatch.group(1).strip() if driverNameMatch else None,
        "isUnverifiedFeatureSet": True,
    }


def writeReport(report: dict[str, object], reportPath: Path | None) -> None:
    """Print the report and optionally persist it as JSON."""
    serializedReport = json.dumps(report, indent=2, sort_keys=True)
    print(serializedReport)
    if reportPath is not None:
        reportPath.parent.mkdir(parents=True, exist_ok=True)
        reportPath.write_text(serializedReport + os.linesep, encoding="utf-8")


def main(arguments: list[str]) -> int:
    """Collect the environment report and return a process exit code."""
    parser = argparse.ArgumentParser(
        description="Report the Barri-Eww rendering environment as JSON")
    parser.add_argument("--native-library", type=Path, default=None)
    parser.add_argument("--report", type=Path, default=None)
    parser.add_argument(
        "--allow-unverified",
        action="store_true",
        help="Exit 0 even when the library or its symbols cannot be verified")
    parsedArguments = parser.parse_args(arguments)

    platformReport = inspectPlatform()
    libraryReport = inspectNativeLibrary(parsedArguments.native_library)
    report: dict[str, object] = {
        "java": inspectJavaVersion(),
        "platform": platformReport,
        "nativeLibrary": libraryReport,
        "capabilities": inspectCapabilities(),
    }
    writeReport(report, parsedArguments.report)

    if parsedArguments.allow_unverified:
        return 0
    if not platformReport["isSupportedHost"]:
        return 2
    if libraryReport.get("isRequested") and not libraryReport.get("isPresent"):
        return 3
    if libraryReport.get("missingSymbols"):
        return 4
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
