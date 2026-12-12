#!/usr/bin/env python3
"""Schrijft StandrBeheer/Localizable.xcstrings en InfoPlist.xcstrings (Nederlands = brontaal, plus Engels).

Zoals in LRbeheer: de sleutels zijn de Nederlandse teksten uit de Swift-code, de Engelse vertalingen staan in
tools/strings_en.json (de Standr-teksten zijn dezelfde als in LRbeheer). Xcode vult bij het bouwen zelf nieuwe
sleutels aan; draai dit script na het toevoegen van vertalingen.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EN = json.loads((ROOT / "tools" / "strings_en.json").read_text())


def unit(v):
    return {"stringUnit": {"state": "translated", "value": v}}


def catalog(entries):
    return {"sourceLanguage": "nl", "version": "1.0", "strings": entries}


def main():
    strings = {nl: {"localizations": {"en": unit(en), "nl": unit(nl)}} for nl, en in sorted(EN.items())}
    (ROOT / "StandrBeheer" / "Localizable.xcstrings").write_text(json.dumps(catalog(strings), indent=2, ensure_ascii=False) + "\n")
    info = {
        "CFBundleDisplayName": ("StandrBeheer", "StandrBeheer"),
        "CFBundleName": ("StandrBeheer", "StandrBeheer"),
        "NSFaceIDUsageDescription": ("StandrBeheer gebruikt Face ID om het beheer af te schermen.",
                                     "StandrBeheer uses Face ID to protect the admin app."),
    }
    entries = {k: {"localizations": {"nl": unit(nl), "en": unit(en)}} for k, (nl, en) in info.items()}
    (ROOT / "StandrBeheer" / "InfoPlist.xcstrings").write_text(json.dumps(catalog(entries), indent=2, ensure_ascii=False) + "\n")
    print(f"{len(strings)} teksten, {len(entries)} Info.plist-teksten")


if __name__ == "__main__":
    main()
