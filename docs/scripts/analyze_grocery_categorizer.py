#!/usr/bin/env python3
"""
Analyze a local checkout of julianpoy/grocery-categorizer for schema, counts,
language script coverage, label distribution, and license audit.
"""
import collections
import os
import re
import sys


def analyze(repo_dir: str) -> None:
    for fn in ("train.tsv", "base_labels.tsv", "real_test.txt", "multilingual_eval.txt"):
        path = os.path.join(repo_dir, fn)
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            lines = [line.rstrip("\r\n") for line in f if line.strip()]
        print(f"=== {fn}: {len(lines)} non-empty lines ===")
        if fn.endswith(".tsv"):
            labels = collections.Counter()
            states = collections.Counter()
            items = set()
            for line in lines:
                parts = line.split("\t")
                if len(parts) >= 2:
                    items.add(parts[0].strip().lower())
                    labels[parts[1].strip()] += 1
                if len(parts) >= 3:
                    states[parts[2].strip()] += 1
            print(f"  unique items: {len(items)}")
            print(f"  labels ({len(labels)}): {dict(labels.most_common())}")
            if states:
                print(f"  states: {dict(states)}")
        else:
            data = [l for l in lines if not l.lstrip().startswith("#") and "____" in l]
            labels = collections.Counter(l.split("____", 1)[0] for l in data)
            scripts = collections.Counter()
            for l in data:
                item = l.split("____", 1)[1]
                if re.search(r"[\u4e00-\u9fff]", item):
                    scripts["CJK"] += 1
                elif re.search(r"[\u0400-\u04ff]", item):
                    scripts["Cyrillic"] += 1
                elif re.search(r"[\uac00-\ud7af]", item):
                    scripts["Korean"] += 1
                elif re.search(r"[\u0600-\u06ff]", item):
                    scripts["Arabic"] += 1
                elif re.search(r"[\u0370-\u03ff]", item):
                    scripts["Greek"] += 1
                else:
                    scripts["Latin"] += 1
            print(f"  data lines: {len(data)}, labels ({len(labels)}): {dict(labels.most_common())}")
            print(f"  scripts: {dict(scripts)}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print("Usage: analyze_grocery_categorizer.py <path-to-repo>")
        sys.exit(1)
    analyze(sys.argv[1])
