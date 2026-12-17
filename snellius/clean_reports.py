#!/usr/bin/env python3
"""Copy a benchmark reports folder, keeping only results.json and benchmark-full.log.

Preserves the folder hierarchy. Any file named `results.json` or
`benchmark-full.log` anywhere under the source tree is copied to the
corresponding location in the destination tree; everything else is skipped.

Usage:
    python3 clean_reports.py <source> <dest>
"""

import argparse
import shutil
import sys
from pathlib import Path

# Files we care about, matched by name regardless of location.
KEEP = {"results.json", "benchmark-full.log"}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="source reports folder")
    parser.add_argument("dest", type=Path, help="destination folder (created if missing)")
    args = parser.parse_args()

    src = args.source.resolve()
    dst = args.dest.resolve()

    if not src.is_dir():
        print(f"error: source is not a directory: {src}", file=sys.stderr)
        return 1
    if dst == src or dst.is_relative_to(src):
        print("error: destination must not be inside the source", file=sys.stderr)
        return 1

    copied = 0
    for path in src.rglob("*"):
        if not path.is_file() or path.name not in KEEP:
            continue
        rel = path.relative_to(src)
        target = dst / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, target)
        copied += 1
        print(f"  {rel}")

    print(f"\nCopied {copied} file(s) to {dst}")
    return 0


if __name__ == "__main__":
    sys.exit(main())