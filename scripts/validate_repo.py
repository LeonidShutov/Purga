#!/usr/bin/env python3
"""Static repository validation checks for Purga (Forest Aura)."""

from __future__ import annotations

import pathlib
import re
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
APP_DIR = ROOT / "app"
RAW_DIR = APP_DIR / "src" / "main" / "res" / "raw"
MANIFEST_PATH = APP_DIR / "src" / "main" / "AndroidManifest.xml"
SOUND_MANAGER_PATH = APP_DIR / "src" / "main" / "java" / "com" / "leonidshutov" / "purga" / "SoundManager.kt"
CREDITS_PATH = ROOT / "SOUND_CREDITS.md"
STRINGS_EN_PATH = APP_DIR / "src" / "main" / "res" / "values" / "strings.xml"
STRINGS_RU_PATH = APP_DIR / "src" / "main" / "res" / "values-ru" / "strings.xml"
FASTLANE_DIR = ROOT / "fastlane" / "metadata" / "android"

FORBIDDEN_TAG_TOKENS = ("british broadcasting", "bbc", "remarc")
FORMAT_SPEC_RE = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]")


def fail(errors: list[str], message: str) -> None:
    errors.append(message)


def check_no_internet_permission(errors: list[str]) -> None:
    paths = [MANIFEST_PATH]
    merged_dir = APP_DIR / "build" / "intermediates" / "merged_manifest"
    if merged_dir.exists():
        paths.extend(sorted(merged_dir.rglob("AndroidManifest.xml")))

    for path in paths:
        tree = ET.parse(path)
        root = tree.getroot()
        ns = "{http://schemas.android.com/apk/res/android}name"
        for elem in root.findall("uses-permission"):
            name = elem.attrib.get(ns, "")
            if name == "android.permission.INTERNET":
                fail(errors, f"Forbidden INTERNET permission found in {path.relative_to(ROOT)}")
            if path != MANIFEST_PATH and name == "android.permission.ACCESS_NETWORK_STATE":
                fail(errors, f"Unexpected ACCESS_NETWORK_STATE permission found in {path.relative_to(ROOT)}")


def parse_sound_catalog_and_presets() -> tuple[set[str], set[str]]:
    text = SOUND_MANAGER_PATH.read_text(encoding="utf-8")
    catalog_match = re.search(r"private val soundCatalog = listOf\((.*?)\n    \)", text, re.S)
    if not catalog_match:
        raise RuntimeError("Could not locate soundCatalog in SoundManager.kt")
    catalog_keys = set(re.findall(r'SoundEntry\(R\.raw\.([a-z0-9_]+),\s*"([a-z0-9_]+)"', catalog_match.group(1)))
    if not catalog_keys:
        raise RuntimeError("soundCatalog parsed empty")
    mismatched = [a for a, b in catalog_keys if a != b]
    if mismatched:
        raise RuntimeError(f"soundCatalog raw res vs fileName mismatch for: {mismatched}")
    preset_keys = set(re.findall(r'MixSoundState\("([a-z0-9_]+)"', text))
    return {k for k, _ in catalog_keys}, preset_keys


def check_audio_catalog_and_credits(errors: list[str]) -> None:
    raw_keys = {p.stem for p in RAW_DIR.glob("*.ogg")}
    catalog_keys, preset_keys = parse_sound_catalog_and_presets()
    credits_text = CREDITS_PATH.read_text(encoding="utf-8")
    credit_keys = set(re.findall(r"^- `([a-z0-9_]+)`", credits_text, re.M))

    if raw_keys != catalog_keys:
        missing_in_catalog = sorted(raw_keys - catalog_keys)
        missing_in_raw = sorted(catalog_keys - raw_keys)
        fail(errors, f"raw/*.ogg vs soundCatalog mismatch: missing_in_catalog={missing_in_catalog}, missing_in_raw={missing_in_raw}")

    if raw_keys != credit_keys:
        missing_in_credits = sorted(raw_keys - credit_keys)
        extra_in_credits = sorted(credit_keys - raw_keys)
        fail(errors, f"raw/*.ogg vs SOUND_CREDITS.md mismatch: missing_in_credits={missing_in_credits}, extra_in_credits={extra_in_credits}")

    invalid_presets = sorted(preset_keys - catalog_keys)
    if invalid_presets:
        fail(errors, f"Built-in presets reference unknown sound keys: {invalid_presets}")

    # Sanity-check sound labels referenced in soundCatalog exist in strings.xml
    en_root = ET.parse(STRINGS_EN_PATH).getroot()
    en_names = {el.attrib["name"] for el in en_root.findall("string") if "name" in el.attrib}
    text = SOUND_MANAGER_PATH.read_text(encoding="utf-8")
    label_refs = set(re.findall(r"R\.string\.(sound_[a-z0-9_]+)", text))
    missing_labels = sorted(label_refs - en_names)
    if missing_labels:
        fail(errors, f"soundCatalog references missing string resources: {missing_labels}")


def read_opus_tags(path: pathlib.Path) -> str:
    """Parse Ogg Opus comment header (OpusTags) without requiring ffprobe."""
    data = path.read_bytes()[:65536]
    marker = data.find(b"OpusTags")
    if marker < 0:
        return ""
    pos = marker + 8
    if pos + 4 > len(data):
        return ""
    vendor_len = struct.unpack_from("<I", data, pos)[0]
    pos += 4
    vendor = data[pos : pos + vendor_len].decode("utf-8", errors="ignore")
    pos += vendor_len
    parts = [vendor]
    if pos + 4 <= len(data):
        count = struct.unpack_from("<I", data, pos)[0]
        pos += 4
        for _ in range(min(count, 128)):
            if pos + 4 > len(data):
                break
            length = struct.unpack_from("<I", data, pos)[0]
            pos += 4
            if pos + length > len(data):
                break
            parts.append(data[pos : pos + length].decode("utf-8", errors="ignore"))
            pos += length
    return "\n".join(parts)


def check_audio_metadata_tags(errors: list[str]) -> None:
    ogg_files = sorted(RAW_DIR.glob("*.ogg"))
    has_ffprobe = False
    try:
        res = subprocess.run(["ffprobe", "-version"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)
        has_ffprobe = res.returncode == 0
    except FileNotFoundError:
        has_ffprobe = False

    for path in ogg_files:
        tag_text = ""
        if has_ffprobe:
            proc = subprocess.run(
                ["ffprobe", "-v", "quiet", "-show_entries", "format_tags:stream_tags", "-of", "default=nw=1", str(path)],
                capture_output=True,
                text=True,
                check=False,
            )
            tag_text = proc.stdout
        else:
            tag_text = read_opus_tags(path)
        lowered = tag_text.lower()
        for token in FORBIDDEN_TAG_TOKENS:
            if token in lowered:
                fail(errors, f"Forbidden metadata tag token '{token}' found in {path.relative_to(ROOT)}: {tag_text.strip()}")


def extract_strings(path: pathlib.Path) -> tuple[dict[str, str], dict[str, set[str]]]:
    root = ET.parse(path).getroot()
    strings: dict[str, str] = {}
    plurals: dict[str, set[str]] = {}
    for el in root.findall("string"):
        if el.attrib.get("translatable") == "false":
            continue
        name = el.attrib.get("name")
        if name:
            strings[name] = "".join(el.itertext())
    for el in root.findall("plurals"):
        name = el.attrib.get("name")
        if name:
            plurals[name] = {item.attrib.get("quantity", "") for item in el.findall("item")}
    return strings, plurals


def check_string_parity(errors: list[str]) -> None:
    en_strings, en_plurals = extract_strings(STRINGS_EN_PATH)
    ru_strings, ru_plurals = extract_strings(STRINGS_RU_PATH)

    missing_in_ru = sorted(set(en_strings) - set(ru_strings))
    extra_in_ru = sorted(set(ru_strings) - set(en_strings))
    if missing_in_ru:
        fail(errors, f"Strings missing in values-ru/strings.xml: {missing_in_ru}")
    if extra_in_ru:
        fail(errors, f"Extra strings in values-ru/strings.xml: {extra_in_ru}")

    for key in sorted(set(en_strings) & set(ru_strings)):
        en_specs = sorted(s for s in FORMAT_SPEC_RE.findall(en_strings[key]) if s != "%%")
        ru_specs = sorted(s for s in FORMAT_SPEC_RE.findall(ru_strings[key]) if s != "%%")
        if en_specs != ru_specs:
            fail(errors, f"Format specifier mismatch for string '{key}': EN={en_specs} RU={ru_specs}")

    missing_plurals = sorted(set(en_plurals) - set(ru_plurals))
    if missing_plurals:
        fail(errors, f"Plurals missing in values-ru/strings.xml: {missing_plurals}")


def read_image_size(path: pathlib.Path) -> tuple[int, int] | None:
    header = path.read_bytes()[:32]
    if header.startswith(b"\x89PNG\r\n\x1a\n") and len(header) >= 24:
        w, h = struct.unpack(">II", header[16:24])
        return w, h
    try:
        from PIL import Image  # type: ignore

        with Image.open(path) as img:
            return img.size
    except Exception:
        return None


def check_fastlane_metadata(errors: list[str]) -> None:
    if not FASTLANE_DIR.exists():
        fail(errors, "Missing fastlane/metadata/android directory")
        return

    for changelog in sorted(FASTLANE_DIR.glob("*/changelogs/*.txt")):
        text = changelog.read_text(encoding="utf-8").strip()
        if not text:
            fail(errors, f"Empty changelog: {changelog.relative_to(ROOT)}")
        if len(text) > 500:
            fail(errors, f"Changelog exceeds Play 500-char limit ({len(text)} chars): {changelog.relative_to(ROOT)}")

    for shot in sorted(FASTLANE_DIR.glob("*/images/phoneScreenshots/*")):
        if shot.suffix.lower() not in {".png", ".jpg", ".jpeg"}:
            continue
        size = read_image_size(shot)
        if size is None:
            continue
        w, h = size
        ratio = max(w, h) / max(1, min(w, h))
        if ratio > 2.0:
            fail(errors, f"Screenshot aspect ratio {ratio:.2f} exceeds Play 2:1 limit ({w}x{h}): {shot.relative_to(ROOT)}")


def main() -> int:
    errors: list[str] = []
    check_no_internet_permission(errors)
    check_audio_catalog_and_credits(errors)
    check_audio_metadata_tags(errors)
    check_string_parity(errors)
    check_fastlane_metadata(errors)

    if errors:
        print("Validation FAILED:")
        for err in errors:
            print(f"  - {err}")
        return 1

    print("Validation PASSED: manifest, audio catalog/credits/tags, EN/RU strings, and Fastlane metadata all OK.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
