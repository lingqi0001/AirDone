"""Regenerate the Android sync engine's offline notices from the locked Cargo graph."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
LEGAL = ROOT / "todo/src/main/assets/legal"


def dependencies():
    rows = set()
    for target in ("aarch64-linux-android", "x86_64-linux-android"):
        tree = subprocess.check_output([
            "cargo", "tree", "--locked", "-p", "quince-mobile", "--target", target,
            "--edges", "normal", "--prefix", "none", "--format", "{p}|{l}|{r}",
        ], cwd=ROOT / "rust", text=True)
        for line in tree.splitlines():
            package, license_id, repo = line.removesuffix(" (*)").split("|")
            name, version = package.split()[:2]
            if not name.startswith("quince-"):
                rows.add((name, version[1:], license_id, repo))
    return sorted(rows)


def texts(folder, name, license_id):
    if name == "ring":
        return sorted(folder.glob("LICENSE*"))
    if name == "unicode-ident":
        return [folder / "LICENSE-UNICODE"]
    if license_id == "MPL-2.0" or ("Apache-2.0" in license_id and " AND " not in license_id):
        return []  # Shared texts below
    for filename in ("LICENSE-MIT", "LICENSE-MIT.md", "LICENSE", "LICENCE", "LICENSE.txt", "LICENSE.md"):
        if (folder / filename).is_file():
            return [folder / filename]
    raise ValueError(f"Missing license for {name}")


def main():
    metadata = subprocess.check_output([
        "cargo", "metadata", "--locked", "--format-version", "1",
        "--filter-platform", "aarch64-linux-android", "--filter-platform", "x86_64-linux-android",
    ], cwd=ROOT / "rust", text=True)
    import json
    folders = {(p["name"], p["version"]): Path(p["manifest_path"]).parent
               for p in json.loads(metadata)["packages"]}
    index = ["Android • quince-mobile • normal dependencies (including procedural macros)"]
    grouped = {}
    for name, version, license_id, repo in dependencies():
        label = f"{name} {version}"
        index.append(f"{label} — {license_id}\n{repo or 'https://crates.io/crates/' + name}")
        folder = folders[name, version]
        for path in texts(folder, name, license_id) + sorted(folder.glob("NOTICE*")):
            grouped.setdefault(path.read_text().strip(), []).append(label)
    sections = ["Apache-2.0 is used where offered as an alternative. MIT is used for Unlicense OR MIT."]
    for body, labels in grouped.items():
        sections.append(", ".join(labels) + "\n\n" + body)
    for identifier in ("Apache-2.0", "MPL-2.0"):
        sections.append((LEGAL / f"licenses/{identifier}.txt").read_text().strip())
    (LEGAL / "notices/Rust-dependencies.txt").write_text("\n\n".join(index) + "\n")
    (LEGAL / "licenses/Rust.txt").write_text("\n\n".join(sections) + "\n")


if __name__ == "__main__":
    main()
