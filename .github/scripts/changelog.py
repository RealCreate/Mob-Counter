#!/usr/bin/env python3
"""Release notes from CHANGELOG.md.

  changelog.py notes OUT_FILE        write the "## Unreleased" part to OUT_FILE (empty file if there is none)
  changelog.py stamp VERSION         rename "## Unreleased" to "## VERSION – <today>" and add a new empty
                                     "## Unreleased" above it (does nothing if Unreleased is empty)
"""
import datetime
import sys

PATH = "CHANGELOG.md"
HEADING = "## Unreleased"


def split(lines):
    """Index of the Unreleased heading and of the next "## " heading after it."""
    start = next(i for i, l in enumerate(lines) if l.strip() == HEADING)
    end = next((i for i in range(start + 1, len(lines)) if lines[i].startswith("## ")), len(lines))
    return start, end


def main():
    lines = open(PATH, encoding="utf-8").read().split("\n")
    start, end = split(lines)
    body = "\n".join(lines[start + 1:end]).strip()
    if sys.argv[1] == "notes":
        open(sys.argv[2], "w", encoding="utf-8").write(body + "\n" if body else "")
    elif sys.argv[1] == "stamp":
        if not body:
            return
        today = datetime.date.today()
        date = f"{today.day} {today.strftime('%B %Y')}"
        lines[start:start + 1] = [HEADING, "", f"## {sys.argv[2]} – {date}"]
        open(PATH, "w", encoding="utf-8").write("\n".join(lines))


main()
