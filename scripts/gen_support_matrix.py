#!/usr/bin/env python3
"""Parse the Android feature and iCloud sync tables from all 11 localized README*.md files
into compact bundled JSON assets under todo/src/main/assets/support_matrix/."""
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "todo", "src", "main", "assets", "support_matrix")

README_MAP = {
    "en": "README.md",
    "zh-Hans": "README.zh-CN.md",
    "zh-Hant": "README.zh-TW.md",
    "ja": "README.ja.md",
    "es": "README.es.md",
    "ko": "README.ko.md",
    "it": "README.it.md",
    "fr": "README.fr.md",
    "ar": "README.ar.md",
    "nl": "README.nl.md",
    "de": "README.de.md",
}

def strip_md(text: str) -> str:
    text = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)
    text = text.replace("**", "").replace("`", "")
    return re.sub(r"\s+", " ", text).strip()

def parse_table_rows(lines):
    rows = []
    for line in lines:
        s = line.strip()
        if not (s.startswith("|") and s.endswith("|")):
            continue
        cells = [c.strip() for c in s.strip("|").split("|")]
        if len(cells) < 3:
            continue
        if all(set(c) <= set("-: ") for c in cells):
            continue
        if cells[2] not in ("✅", "❌"):
            continue
        rows.append({
            "type": strip_md(cells[0]),
            "feature": strip_md(cells[1]),
            "supported": cells[2] == "✅",
        })
    return rows

def parse_section_body(body_lines):
    intro_parts = []
    groups = []
    footer_parts = []
    cur_title = ""
    cur_lines = []
    seen_table = False

    def flush_group():
        nonlocal cur_title, cur_lines, seen_table
        rows = parse_table_rows(cur_lines)
        if rows:
            groups.append({"title": cur_title, "rows": rows})
            seen_table = True
            # Collect prose lines after the last table line inside this group
            last_tbl = max(i for i, l in enumerate(cur_lines) if l.strip().startswith("|"))
            for l in cur_lines[last_tbl + 1:]:
                t = strip_md(l)
                if t:
                    footer_parts.append(t)
        elif cur_title == "":
            for l in cur_lines:
                t = strip_md(l)
                if t:
                    intro_parts.append(t)
        cur_lines = []

    for line in body_lines:
        s = line.strip()
        if s.startswith("### "):
            flush_group()
            cur_title = strip_md(s[4:])
        else:
            if s.startswith("|"):
                seen_table = True
                cur_lines.append(line)
            elif not cur_title and not seen_table and s:
                intro_parts.append(strip_md(s))
            else:
                cur_lines.append(line)
    flush_group()
    return {
        "intro": " ".join(p for p in intro_parts if p),
        "groups": groups,
        "footer": " ".join(p for p in footer_parts if p),
    }

def parse_readme(path: str):
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    sections = []
    cur_heading = None
    cur_lines = []
    for line in lines:
        if line.startswith("## "):
            if cur_heading is not None:
                sections.append((strip_md(cur_heading), cur_lines))
            cur_heading = line[3:]
            cur_lines = []
        elif cur_heading is not None:
            cur_lines.append(line)
    if cur_heading is not None:
        sections.append((strip_md(cur_heading), cur_lines))
    assert len(sections) >= 2, f"Expected >=2 h2 sections in {path}, got {len(sections)}"
    android_heading, android_lines = sections[0]
    icloud_heading, icloud_lines = sections[1]
    android_data = parse_section_body(android_lines)
    icloud_data = parse_section_body(icloud_lines)
    return {
        "android": {"title": android_heading, **android_data},
        "icloud": {"title": icloud_heading, **icloud_data},
    }

def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    summary = {}
    for tag, fname in README_MAP.items():
        data = parse_readme(os.path.join(ROOT, fname))
        a_rows = sum(len(g["rows"]) for g in data["android"]["groups"])
        i_rows = sum(len(g["rows"]) for g in data["icloud"]["groups"])
        assert a_rows >= 30, f"{tag}: unexpected android row count {a_rows}"
        assert i_rows >= 15, f"{tag}: unexpected icloud row count {i_rows}"
        out_path = os.path.join(OUT_DIR, f"{tag}.json")
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        summary[tag] = (a_rows, i_rows, os.path.getsize(out_path))
    for tag, (a, i, sz) in summary.items():
        print(f"  {tag:8s}: android={a:2d} rows, icloud={i:2d} rows, {sz} bytes")

if __name__ == "__main__":
    main()
