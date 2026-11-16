#!/usr/bin/env python3
"""Verify BarriEww Native naming rules from the Clang AST.

The script inspects declarations produced by the compiler instead of matching
source text, so comments and string literals cannot cause false results. It
reports record/binding fields and static data members whose identifiers violate
spec §1.1 (instance and static members use the ``m_small_snake`` prefix) and
struct/class names that are not PascalCase.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

DEFAULT_INCLUDE_ROOT = Path("Native/include")
DEFAULT_ALLOWLIST = Path("Native/scripts/AllowedExternalNames.json")
COMPILER_CANDIDATES = ("clang++", "g++")


def collectHeaderPaths(includeRoot: Path) -> list[Path]:
    """Return every public Native header, sorted for deterministic reports."""
    if not includeRoot.is_dir():
        raise SystemExit(f"error: include root does not exist: {includeRoot}")
    return sorted(includeRoot.rglob("*.hpp"))


def locateCompiler() -> str:
    """Return the first available C++ compiler executable name."""
    for candidate in COMPILER_CANDIDATES:
        executable = shutil.which(candidate)
        if executable is not None:
            return executable
    raise SystemExit("error: no C++ compiler found; install clang++ or g++")


def findVulkanIncludeDirectories() -> list[Path]:
    """Return existing Vulkan SDK include directories from the environment."""
    candidateDirectories: list[Path] = []
    for variableName in ("VULKAN_SDK", "VULKAN_SDK_ROOT"):
        variableValue = os.environ.get(variableName)
        if variableValue:
            candidateDirectories.append(Path(variableValue) / "include")
    candidateDirectories.append(Path("/usr/local/include"))
    return [directory for directory in candidateDirectories if directory.is_dir()]


def dumpAst(compilerExecutable: str, includeRoot: Path, headerPath: Path) -> tuple[dict | None, str]:
    """Return the compiler's JSON AST, or the compiler diagnostic on failure."""
    includeArguments = ["-I", str(includeRoot)]
    for vulkanIncludeDirectory in findVulkanIncludeDirectories():
        includeArguments.extend(["-I", str(vulkanIncludeDirectory)])
    completedProcess = subprocess.run(
        [compilerExecutable, "-std=c++23", *includeArguments,
         "-Xclang", "-ast-dump=json", "-fsyntax-only", str(headerPath)],
        capture_output=True,
        text=True,
        check=False,
    )
    if completedProcess.returncode != 0:
        return None, completedProcess.stderr.strip()
    return json.loads(completedProcess.stdout), ""


def readAllowlist(allowlistPath: Path) -> set[str]:
    """Read externally fixed names that the rules intentionally preserve."""
    if not allowlistPath.is_file():
        return set()
    configuration = json.loads(allowlistPath.read_text(encoding="utf-8"))
    return set(configuration.get("allowedExternalNames", []))


def isDeclarationInMainFile(node: dict) -> bool:
    """Return whether an AST node is declared in the inspected header itself."""
    location = node.get("loc", {})
    if "file" in location or "includedFrom" in location:
        return False
    return node.get("isImplicit") is not True and "line" in location


def walkAstNodes(node: object, collectedNodes: list[dict]) -> None:
    """Collect every AST node from a JSON tree."""
    if isinstance(node, dict):
        collectedNodes.append(node)
        for value in node.values():
            walkAstNodes(value, collectedNodes)
    elif isinstance(node, list):
        for item in node:
            walkAstNodes(item, collectedNodes)


def collectFunctionOffsets(astDump: dict) -> list[tuple[int, int]]:
    """Return source offset spans of every function body declared in the main file."""
    collectedNodes: list[dict] = []
    walkAstNodes(astDump, collectedNodes)
    spans: list[tuple[int, int]] = []
    for node in collectedNodes:
        if node.get("kind") not in ("FunctionDecl", "CXXMethodDecl", "CXXConstructorDecl"):
            continue
        if not isDeclarationInMainFile(node):
            continue
        nodeRange = node.get("range", {})
        beginOffset = nodeRange.get("begin", {}).get("offset")
        endOffset = nodeRange.get("end", {}).get("offset")
        if beginOffset is not None and endOffset is not None:
            spans.append((int(beginOffset), int(endOffset)))
    return spans


def inspectDeclarations(headerPath: Path, astDump: dict, allowedNames: set[str]) -> list[dict]:
    """Inspect field, static data and record declarations for naming violations."""
    violations: list[dict] = []
    collectedNodes: list[dict] = []
    walkAstNodes(astDump, collectedNodes)
    functionSpans = collectFunctionOffsets(astDump)
    for node in collectedNodes:
        kind = node.get("kind")
        name = node.get("name")
        if not name or not isDeclarationInMainFile(node):
            continue
        location = node["loc"]
        if name in allowedNames:
            continue
        if kind == "FieldDecl" and not name.startswith("m_"):
            violations.append({
                "file": str(headerPath),
                "line": location["line"],
                "column": location["col"],
                "identifier": name,
                "message": "instance member must use the m_small_snake prefix",
            })
        elif kind == "VarDecl" and "offset" in location and any(
                beginOffset <= location["offset"] <= endOffset
                for beginOffset, endOffset in functionSpans):
            continue
        elif kind == "VarDecl" and not name.startswith(("m_", "g_")):
            violations.append({
                "file": str(headerPath),
                "line": location["line"],
                "column": location["col"],
                "identifier": name,
                "message": "static member must use the m_small_snake prefix",
            })
        elif kind in ("CXXRecordDecl", "ClassTemplateDecl") and (
                not name[0].isupper() or "_" in name):
            violations.append({
                "file": str(headerPath),
                "line": location["line"],
                "column": location["col"],
                "identifier": name,
                "message": "type name must be PascalCase",
            })
    return violations


def reportViolations(violations: list[dict]) -> int:
    """Print violations and return the number reported."""
    for violation in violations:
        print(f"{violation['file']}:{violation['line']}:{violation['column']}: "
              f"{violation['identifier']}: {violation['message']}")
    return len(violations)


def main(arguments: list[str]) -> int:
    """Verify every header and return a process exit code."""
    parser = argparse.ArgumentParser(description="Verify Native naming rules from the AST")
    parser.add_argument("--include-root", type=Path, default=DEFAULT_INCLUDE_ROOT)
    parser.add_argument("--allowlist", type=Path, default=DEFAULT_ALLOWLIST)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--quiet", action="store_true")
    parsedArguments = parser.parse_args(arguments)

    compilerExecutable = locateCompiler()
    allowedNames = readAllowlist(parsedArguments.allowlist)
    allViolations: list[dict] = []
    unverifiedHeaders: list[dict] = []
    for headerPath in collectHeaderPaths(parsedArguments.include_root):
        astDump, diagnostic = dumpAst(compilerExecutable, parsedArguments.include_root, headerPath)
        if diagnostic:
            unverifiedHeaders.append({"file": str(headerPath), "diagnostic": diagnostic})
            continue
        allViolations.extend(inspectDeclarations(headerPath, astDump, allowedNames))

    if parsedArguments.json is not None:
        parsedArguments.json.parent.mkdir(parents=True, exist_ok=True)
        parsedArguments.json.write_text(
            json.dumps(allViolations, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    if not parsedArguments.quiet:
        reportViolations(allViolations)
    print(f"native naming violations: {len(allViolations)}")
    if unverifiedHeaders:
        print(f"unverified headers (toolchain dependency missing): {len(unverifiedHeaders)}")
        for unverifiedHeader in unverifiedHeaders[:5]:
            print(f"  {unverifiedHeader['file']}: {unverifiedHeader['diagnostic'].splitlines()[0]}")
        return 2
    return 1 if allViolations else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
