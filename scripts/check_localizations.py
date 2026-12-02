#!/usr/bin/env python3
"""Validate Android string resources against the default locale."""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
BASE = RES / "values" / "strings.xml"
PLACEHOLDER = re.compile(r"%(?:\d+\$[sd]|%)")


def load_strings(path: Path) -> dict[str, str]:
    tree = ET.parse(path)
    result: dict[str, str] = {}
    for node in tree.getroot().findall("string"):
        name = node.attrib.get("name")
        if not name:
            raise ValueError(f"{path}: <string> without name")
        if name in result:
            raise ValueError(f"{path}: duplicate string {name}")
        result[name] = "".join(node.itertext())
    return result


def main() -> int:
    errors: list[str] = []
    base = load_strings(BASE)
    for locale_file in sorted(RES.glob("values-*/strings.xml")):
        locale = locale_file.parent.name.removeprefix("values-")
        try:
            translated = load_strings(locale_file)
        except Exception as error:
            errors.append(f"{locale}: {error}")
            continue

        missing = sorted(base.keys() - translated.keys())
        extra = sorted(translated.keys() - base.keys())
        if missing:
            errors.append(f"{locale}: missing keys: {', '.join(missing)}")
        if extra:
            errors.append(f"{locale}: extra keys: {', '.join(extra)}")

        for key in base.keys() & translated.keys():
            expected = sorted(PLACEHOLDER.findall(base[key]))
            actual = sorted(PLACEHOLDER.findall(translated[key]))
            if expected != actual:
                errors.append(
                    f"{locale}: placeholder mismatch for {key}: "
                    f"expected {expected}, got {actual}"
                )

    if errors:
        print("Localization validation failed:", file=sys.stderr)
        for error in errors:
            print(f"- {error}", file=sys.stderr)
        return 1

    locales = sorted(path.parent.name for path in RES.glob("values-*/strings.xml"))
    print(f"Localization OK: {len(base)} keys across {', '.join(locales)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
