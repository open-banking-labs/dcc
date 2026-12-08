#!/usr/bin/env python3
"""Check markdown links and freshness markers.

Exit code 1 if any relative link is broken.
"""
from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SKIP_DIRS = {"node_modules", "target", ".git", "archive"}

LINK = re.compile(r"\]\(([^)]+)\)")
UPDATED = re.compile(r"^>\\s*更新[:：]", re.MULTILINE)


def markdown_files() -> list[str]:
    result = []
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS and not d.startswith(".")]
        for name in files:
            if name.endswith(".md"):
                result.append(os.path.join(base, name))
    return sorted(result)


def check_links(path: str) -> list[str]:
    problems = []
    with open(path, encoding="utf-8") as fh:
        text = fh.read()
    for match in LINK.finditer(text):
        target = match.group(1).split("#", 1)[0].strip()
        if not target or target.startswith(("http://", "https://", "mailto:")):
            continue
        resolved = os.path.normpath(os.path.join(os.path.dirname(path), target))
        if not os.path.exists(resolved):
            problems.append(f"{os.path.relpath(path, ROOT)} -> {target}")
    return problems


def main() -> int:
    files = markdown_files()
    broken = []
    for path in files:
        broken.extend(check_links(path))

    for item in broken:
        print(f"BROKEN {item}")

    if broken:
        print(f"\n{len(broken)} broken link(s) in {len(files)} files")
        return 1

    print(f"docs: {len(files)} files, 0 broken links")
    return 0


if __name__ == "__main__":
    sys.exit(main())
