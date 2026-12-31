#!/usr/bin/env python3
"""Shared iOS + Android text table.

localization/strings.json is the single source of truth. Each row is one sentence:
  {"ios": [keys], "ios_widget": [keys], "ios_plist": [keys], "android": [keys],
   "kind": "plural" | "array"            (omitted for plain text)
   "text": {"en": "...", "zh-Hans": "..."},
   "args": {"ios": ["%lld", ...], "android": ["%1$d", ...]}, "raw": {...optional}}

  ios        -> TodoReminders/<lang>.lproj/Localizable.strings (+ .stringsdict for plurals)
  ios_widget -> TodoDesktopWidgets/<lang>.lproj/Localizable.strings
  ios_plist  -> TodoReminders/<lang>.lproj/InfoPlist.strings (English lives in Info.plist)
  ios_watch  -> WatchOS/<lang>.lproj/Localizable.strings (Apple Watch app; no .stringsdict, plurals use "other")
  android    -> todo/src/main/res/<values-xx>/*.xml (<string>, <plurals>, <string-array>)

Placeholders inside "text" are written {1}, {2} ... and rendered per platform from "args".
Plural text is {"one": "...", "other": "..."} (any CLDR category); array text is a list.

  python scripts/l10n.py apply   # write the table into both apps (only changed values are touched)
  python scripts/l10n.py check   # exit 1 if any app file differs from the table
Adding a language: add it to "locales" (tag, ios, android, name = its own name) and a "text" entry per row,
then run apply. Both apps list it in their language picker automatically.
Untranslated rows fall back to English on both platforms.
"""
import glob, html, json, os, re, sys
from xml.sax.saxutils import escape as xml_escape

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
TABLE = os.path.join(ROOT, "localization", "strings.json")
ITD = os.environ.get("ITD_DIR", os.path.join(os.path.dirname(ROOT), "ITD"))
RES = os.path.join(ROOT, "todo", "src", "main", "res")
IOS_FILES = {
    "ios": ("TodoReminders", "Localizable.strings"),
    "ios_widget": ("TodoDesktopWidgets", "Localizable.strings"),
    "ios_plist": ("TodoReminders", "InfoPlist.strings"),
    "ios_watch": ("WatchOS", "Localizable.strings"),
}
PLATFORMS = list(IOS_FILES) + ["android"]
QUANTITIES = ["zero", "one", "two", "few", "many", "other"]

IOS_ENTRY = re.compile(r'^"((?:[^"\\]|\\.)*)"\s*=\s*"((?:[^"\\]|\\.)*)";', re.M)
AND_STRING = re.compile(r'(<string name="([^"]+)"[^>]*>)(.*?)(</string>)', re.S)
AND_BLOCK = re.compile(r'([ \t]*)<(plurals|string-array) name="([^"]+)"[^>]*>(.*?)</\2>', re.S)
AND_ITEM = re.compile(r'<item(?: quantity="(\w+)")?[^>]*>(.*?)</item>', re.S)
IOS_SPEC = re.compile(r"%(?:(\d+)\$)?(lld|ld|d|@|\.\d+f|f|s)")
AND_SPEC = re.compile(r"%(?:(\d+)\$)?(\.\d+f|[sdf])")


def family(plat):
    return "android" if plat == "android" else "ios"


# ---------- escaping ----------
def ios_unescape(s):
    return re.sub(r'\\(["\\n t])', lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), s)


def ios_escape(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")


def and_unescape(raw):
    s = raw.strip()
    if len(s) >= 2 and s[0] == '"' and s[-1] == '"':
        s = s[1:-1]
    s = html.unescape(s)
    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)", lambda m: chr(int(m.group(1)[1:], 16)) if m.group(1)[0] == "u" and len(m.group(1)) == 5
                  else {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), s)


def and_escape(s):
    out = s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") \
        .replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    if out.startswith(("@", "?")):
        out = "\\" + out
    return f'"{out}"' if out != out.strip() or "  " in out or out == "" else out


# ---------- placeholders ----------
def neutral(text, spec_re):
    """'%1$s of %2$d' -> ('{1} of {2}', ['%1$s', '%2$d'])"""
    args, n = {}, 0

    def sub(m):
        nonlocal n
        n += 1
        idx = int(m.group(1)) if m.group(1) else n
        args[idx] = m.group(0)
        return "{%d}" % idx
    t = spec_re.sub(sub, text.replace("{", "\x01").replace("}", "\x02"))
    return t, [args[i] for i in sorted(args)]


def neutral_any(value, spec_re):
    if isinstance(value, dict):
        return {q: neutral(v, spec_re)[0] for q, v in value.items()}
    if isinstance(value, list):
        return [neutral(v, spec_re)[0] for v in value]
    return neutral(value, spec_re)[0]


def render(text, args, positional):
    if isinstance(text, dict):
        return {q: render(v, args, positional) for q, v in text.items()}
    if isinstance(text, list):
        return [render(v, args, positional) for v in text]
    text = text.replace("\x01", "{").replace("\x02", "}")
    order = [int(x) for x in re.findall(r"\{(\d+)\}", text)]
    in_order = order == list(range(1, len(order) + 1))

    def sub(m):
        i = int(m.group(1))
        spec = args[i - 1] if i - 1 < len(args) else "%@"
        if not in_order or positional:
            spec = re.sub(r"^%(\d+\$)?", "%%%d$" % i, spec)
        return spec
    return re.sub(r"\{(\d+)\}", sub, text)


def platform_text(row, plat, loc):
    fam = family(plat)
    raw = row.get("raw", {}).get(fam, {}).get(loc)
    if raw is not None:
        return raw
    t = row.get("text", {}).get(fam + ":" + loc, row.get("text", {}).get(loc))
    if t is None:
        return None
    args = row.get("args", {}).get(fam, [])
    return render(t, args, any("$" in a for a in args))


# ---------- reading the apps ----------
def ios_path(plat, loc):
    folder, name = IOS_FILES[plat]
    return os.path.join(ITD, folder, f"{loc}.lproj", name)


def read_ios(plat, loc):
    p = ios_path(plat, loc)
    if not os.path.exists(p):
        return {}
    return {ios_unescape(k): ios_unescape(v) for k, v in IOS_ENTRY.findall(open(p, encoding="utf-8").read())}


def read_android(values_dir):
    out = {}
    for p in sorted(glob.glob(os.path.join(RES, values_dir, "*.xml"))):
        src = open(p, encoding="utf-8").read()
        for _, k, v, _ in AND_STRING.findall(src):
            out[k] = and_unescape(v)
        for _, kind, k, body in AND_BLOCK.findall(src):
            items = AND_ITEM.findall(body)
            out[k] = {q: and_unescape(v) for q, v in items} if kind == "plurals" else [and_unescape(v) for _, v in items]
    return out


# ---------- writing ----------
def write_ios(plat, loc, values):
    """values: key -> text (plural dicts use their 'other' form here). Changed keys rewritten in place."""
    values = {k: (v["other"] if isinstance(v, dict) else v) for k, v in values.items()}
    p = ios_path(plat, loc)
    src = open(p, encoding="utf-8").read() if os.path.exists(p) else ""
    seen, changed = set(), 0

    def sub(m):
        nonlocal changed
        k = ios_unescape(m.group(1))
        seen.add(k)
        if k in values and ios_unescape(m.group(2)) != values[k]:
            changed += 1
            return f'"{m.group(1)}" = "{ios_escape(values[k])}";'
        return m.group(0)
    src = IOS_ENTRY.sub(sub, src)
    extra = [k for k in values if k not in seen]
    if extra:
        src = src.rstrip("\n") + ("\n" if src else "") + "".join(f'"{ios_escape(k)}" = "{ios_escape(values[k])}";\n' for k in extra)
    if changed or extra:
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, "w", encoding="utf-8", newline="\n").write(src)
    return changed + len(extra)


def stringsdict(plurals):
    """plurals: key -> {quantity: iOS format text}"""
    out = ['<?xml version="1.0" encoding="UTF-8"?>',
           '<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">',
           '<!-- Generated by Glasmio/scripts/l10n.py from localization/strings.json -->',
           '<plist version="1.0">', '<dict>']
    for key in sorted(plurals):
        forms = plurals[key]
        # the counted argument is the integer one; everything else stays positional inside the forms
        specs = IOS_SPEC.findall(forms["other"])
        idx = next((int(pos) if pos else i for i, (pos, t) in enumerate(specs, 1) if t in ("lld", "ld", "d")), 1)
        out += [f"\t<key>{xml_escape(key)}</key>", "\t<dict>",
                "\t\t<key>NSStringLocalizedFormatKey</key>", f"\t\t<string>%{idx}$#@n@</string>",
                "\t\t<key>n</key>", "\t\t<dict>",
                "\t\t\t<key>NSStringFormatSpecTypeKey</key>", "\t\t\t<string>NSStringPluralRuleType</string>",
                "\t\t\t<key>NSStringFormatValueTypeKey</key>", "\t\t\t<string>lld</string>"]
        for q in QUANTITIES:
            if q in forms:
                out += [f"\t\t\t<key>{q}</key>", f"\t\t\t<string>{xml_escape(forms[q])}</string>"]
        out += ["\t\t</dict>", "\t</dict>"]
    return "\n".join(out + ["</dict>", "</plist>", ""])


def stringsdict_path(loc):
    return os.path.join(ITD, "TodoReminders", f"{loc}.lproj", "Localizable.stringsdict")


def ios_positional(text):
    n = 0

    def sub(m):
        nonlocal n
        n += 1
        return m.group(0) if m.group(1) else "%%%d$%s" % (n, m.group(2))
    return IOS_SPEC.sub(sub, text)


def plural_forms(values):
    return {k: {q: ios_positional(t) for q, t in v.items()} for k, v in values.items() if isinstance(v, dict)}


def and_block(indent, kind, key, value):
    inner = indent + "    "
    if kind == "plurals":
        items = [f'{inner}<item quantity="{q}">{and_escape(value[q])}</item>' for q in QUANTITIES if q in value]
    else:
        items = [f"{inner}<item>{and_escape(v)}</item>" for v in value]
    return f'{indent}<{kind} name="{key}">\n' + "\n".join(items) + f"\n{indent}</{kind}>"


def write_android(values_dir, values):
    total, seen = 0, set()
    gen_path = os.path.join(RES, values_dir, "shared_generated_strings.xml")
    for p in sorted(glob.glob(os.path.join(RES, values_dir, "*.xml"))):
        if os.path.abspath(p) == os.path.abspath(gen_path):
            continue
        src = open(p, encoding="utf-8").read()
        changed = 0

        def sub_string(m):
            nonlocal changed
            k = m.group(2)
            seen.add(k)
            if k in values and and_unescape(m.group(3)) != values[k]:
                changed += 1
                return m.group(1) + and_escape(values[k]) + m.group(4)
            return m.group(0)

        def sub_block(m):
            nonlocal changed
            indent, kind, k, body = m.groups()
            seen.add(k)
            items = AND_ITEM.findall(body)
            cur = {q: and_unescape(v) for q, v in items} if kind == "plurals" else [and_unescape(v) for _, v in items]
            if k in values and cur != values[k]:
                changed += 1
                return and_block(indent, kind, k, values[k])
            return m.group(0)
        new = AND_BLOCK.sub(sub_block, AND_STRING.sub(sub_string, src))
        if changed:
            open(p, "w", encoding="utf-8", newline="\n").write(new)
            total += changed
    extra = {k: v for k, v in values.items() if k not in seen}
    if extra:
        body = []
        for k, v in sorted(extra.items()):
            if isinstance(v, dict):
                body.append(and_block("    ", "plurals", k, v))
            elif isinstance(v, list):
                body.append(and_block("    ", "string-array", k, v))
            else:
                body.append(f'    <string name="{k}">{and_escape(v)}</string>')
        want = (
            '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by scripts/l10n.py from localization/strings.json -->\n'
            '<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="MissingTranslation">\n' + "\n".join(body) + "\n</resources>\n"
        )
        have = open(gen_path, encoding="utf-8").read() if os.path.exists(gen_path) else None
        if have != want:
            os.makedirs(os.path.dirname(gen_path), exist_ok=True)
            open(gen_path, "w", encoding="utf-8", newline="\n").write(want)
            total += len(extra)
    return total


def targets(table):
    """-> {(platform, locale_dir): {key: text}}"""
    out = {}
    for loc in table["locales"]:
        tag = loc["tag"]
        for plat in PLATFORMS:
            vals = {}
            for row in table["rows"]:
                for k in row.get(plat, []):
                    t = platform_text(row, plat, tag)
                    if t is None:
                        continue
                    if plat != "android" and tag == "en" and (plat == "ios_plist" or t == k or (isinstance(t, dict) and t.get("other") == k)):
                        if not isinstance(t, dict):
                            continue  # English comes from the key / Info.plist
                        vals[k] = t  # still needed for the English .stringsdict
                        continue
                    vals[k] = t
            out[(plat, loc["android"] if plat == "android" else loc["ios"])] = vals
    return out


def locale_list_xml(table):
    """Android language picker options; iOS reads its .lproj folders instead."""
    def array(name, values):
        items = "".join(f"        <item>{and_escape(v)}</item>\n" for v in values)
        return f'    <string-array name="{name}" translatable="false">\n{items}    </string-array>\n'
    locs = table["locales"]
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            "<!-- Generated by scripts/l10n.py from localization/strings.json -->\n<resources>\n"
            + array("app_locale_tags", [l["tag"] for l in locs])
            + array("app_locale_names", [l.get("name", l["tag"]) for l in locs])
            + "</resources>\n")


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "check"
    table = json.load(open(TABLE, encoding="utf-8"))
    diffs = 0
    p = os.path.join(RES, "values", "app_locales.xml")
    want = locale_list_xml(table)
    if (open(p, encoding="utf-8").read() if os.path.exists(p) else None) != want:
        diffs += 1
        if cmd == "apply":
            open(p, "w", encoding="utf-8", newline="\n").write(want)
        print(f"android    language list {'written' if cmd == 'apply' else 'differs'}")
    for (plat, d), vals in targets(table).items():
        if plat == "ios":
            plurals = plural_forms(vals)
            p = stringsdict_path(d)
            want = stringsdict(plurals) if plurals else None
            have = open(p, encoding="utf-8").read() if os.path.exists(p) else None
            if want != have:
                diffs += 1
                if cmd == "apply" and want:
                    os.makedirs(os.path.dirname(p), exist_ok=True)
                    open(p, "w", encoding="utf-8", newline="\n").write(want)
                print(f"ios      {d:10} stringsdict {'written' if cmd == 'apply' else 'differs'} ({len(plurals)} plurals)")
            if plat == "ios" and d == "en":
                vals = {k: v for k, v in vals.items() if not (isinstance(v, dict) and v.get("other") == k)}
        if cmd == "apply":
            n = write_android(d, vals) if plat == "android" else write_ios(plat, d, vals)
            print(f"{plat:10} {d:10} updated {n}")
            diffs += n
        else:
            cur = read_android(d) if plat == "android" else read_ios(plat, d)
            norm = (lambda v: v) if plat == "android" else (lambda v: v["other"] if isinstance(v, dict) else v)
            bad = [k for k, v in vals.items() if cur.get(k) != norm(v)]
            for k in bad[:20]:
                print(f"{plat} {d} {k!r}: app={cur.get(k)!r} table={vals[k]!r}")
            print(f"{plat:10} {d:10} differs {len(bad)}")
            diffs += len(bad)
    if cmd == "check" and diffs:
        sys.exit(1)


if __name__ == "__main__":
    main()
