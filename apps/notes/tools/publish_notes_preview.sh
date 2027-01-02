#!/usr/bin/env bash
# Publish a locally built & signed Notes APK into lingqi0001/AirDone WITHOUT
# touching Reminders' update.json, README.md, or the repository's "Latest" release.
#
# Usage:
#   NOTES_BY_LOCALE_FILE=/path/to/notes.json ./tools/publish_notes_preview.sh "Fallback note"
# Or SKIP_BUILD=1 if notes/build/outputs/apk/release/notes-release.apk is already built & signed.
set -euo pipefail

REPO="${UPDATE_REPO:-lingqi0001/AirDone}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GRADLE_FILE="$ROOT/notes/build.gradle.kts"
SIGNED_SRC="$ROOT/notes/build/outputs/apk/release/notes-release.apk"
UNSIGNED_SRC="$ROOT/notes/build/outputs/apk/release/notes-release-unsigned.apk"
NOTES="${1:-Initial public preview build of Notes for Android.}"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.1.12297006}"
export PATH="/Users/moss/.rustup/toolchains/stable-aarch64-apple-darwin/bin:$HOME/.cargo/bin:$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:/opt/homebrew/bin:$PATH"

VERSION_CODE="$(sed -nE 's/.*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' "$GRADLE_FILE" | head -n 1)"
VERSION_NAME="$(sed -nE 's/.*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
test -n "$VERSION_CODE" && test -n "$VERSION_NAME"
TAG="notes-v${VERSION_NAME}"
ASSET_NAME="notes-${VERSION_NAME}-${VERSION_CODE}.apk"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
    (cd "$ROOT" && ./gradlew :notes:assembleRelease -PskipRust --offline --console=plain)
fi

BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -mindepth 1 -type d | sort | tail -n 1)"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
OUT_APK="$TMP_DIR/$ASSET_NAME"

if [ -f "$SIGNED_SRC" ]; then
    cp "$SIGNED_SRC" "$OUT_APK"
elif [ -f "$UNSIGNED_SRC" ]; then
    PROPS="$HOME/.notes-signing/signing.properties"
    test -f "$PROPS"
    KS="$(grep '^storeFile=' "$PROPS" | cut -d= -f2-)"
    ALIAS="$(grep '^keyAlias=' "$PROPS" | cut -d= -f2-)"
    STORE_PASS="$(grep '^storePassword=' "$PROPS" | cut -d= -f2-)"
    KEY_PASS="$(grep '^keyPassword=' "$PROPS" | cut -d= -f2-)"
    ALIGNED="$TMP_DIR/aligned.apk"
    "$ZIPALIGN" -f -p 4 "$UNSIGNED_SRC" "$ALIGNED"
    NOTES_STORE_PASS="$STORE_PASS" NOTES_KEY_PASS="$KEY_PASS" "$APKSIGNER" sign \
        --ks "$KS" \
        --ks-key-alias "$ALIAS" \
        --ks-pass env:NOTES_STORE_PASS \
        --key-pass env:NOTES_KEY_PASS \
        --out "$OUT_APK" \
        "$ALIGNED"
else
    echo "Missing built release APK under notes/build/outputs/apk/release/" >&2
    exit 1
fi

"$APKSIGNER" verify "$OUT_APK" >/dev/null
SHA256="$(shasum -a 256 "$OUT_APK" | awk '{print $1}')"
SIZE_BYTES="$(stat -f%z "$OUT_APK")"
PUBLISHED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
APK_URL="https://github.com/${REPO}/releases/download/${TAG}/${ASSET_NAME}"

NOTES_JSON_TMP="$TMP_DIR/notes_by_locale.json"
RELEASE_NOTES_TMP="$TMP_DIR/release_notes.md"
python3 - "$NOTES_JSON_TMP" "$RELEASE_NOTES_TMP" "$NOTES" "$VERSION_CODE" "$SHA256" "${NOTES_BY_LOCALE_FILE:-}" <<'PY'
import json, os, sys
notes_out, md_out, fallback, code, sha, notes_file = sys.argv[1:]
mapping = {}
if notes_file:
    with open(notes_file, encoding="utf-8") as f:
        loaded = json.load(f)
        for k, v in loaded.items():
            if isinstance(v, str) and v.strip():
                mapping[k.strip()] = v.strip()
with open(notes_out, "w", encoding="utf-8") as f:
    json.dump(mapping, f, ensure_ascii=False, indent=2)
parts = []
if mapping:
    for tag, text in mapping.items():
        parts.append(f"<!-- lang:{tag} -->\n{text}")
else:
    parts.append(fallback)
parts.append(f"\nversionCode: {code}\nSHA-256: `{sha}`")
with open(md_out, "w", encoding="utf-8") as f:
    f.write("\n\n".join(parts) + "\n")
PY

if gh release view "$TAG" --repo "$REPO" >/dev/null 2>&1; then
    gh release upload "$TAG" "$OUT_APK" --repo "$REPO" --clobber
    gh release edit "$TAG" --repo "$REPO" --latest=false --title "Notes ${TAG} (${VERSION_CODE})" --notes-file "$RELEASE_NOTES_TMP"
else
    gh release create "$TAG" "$OUT_APK" --repo "$REPO" --latest=false --title "Notes ${TAG} (${VERSION_CODE})" --notes-file "$RELEASE_NOTES_TMP"
fi

CLONE_DIR="$TMP_DIR/repo"
gh repo clone "$REPO" "$CLONE_DIR" -- --depth 1
python3 - "$CLONE_DIR/update-notes.json" "$VERSION_CODE" "$VERSION_NAME" "$TAG" "$APK_URL" "$SHA256" "$SIZE_BYTES" "$NOTES" "$NOTES_JSON_TMP" "$PUBLISHED_AT" <<'PY'
import json, sys
out_path, code, name, tag, url, sha, size, notes, notes_json, pub = sys.argv[1:]
with open(notes_json, encoding="utf-8") as f:
    by_locale = json.load(f)
data = {
    "versionCode": int(code),
    "versionName": name,
    "tag": tag,
    "apkUrl": url,
    "sha256": sha,
    "sizeBytes": int(size),
    "notes": by_locale.get("en", notes),
    "publishedAt": pub,
}
if by_locale:
    data["notesByLocale"] = by_locale
with open(out_path, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY

git -C "$CLONE_DIR" add update-notes.json
if ! git -C "$CLONE_DIR" diff --cached --quiet; then
    git -C "$CLONE_DIR" commit -m "Publish Notes ${TAG} (${VERSION_CODE})"
    git -C "$CLONE_DIR" push origin HEAD:main
fi

echo "Published Notes ${TAG} (${VERSION_CODE}) to https://github.com/${REPO}/releases/tag/${TAG} (latest=false)"
echo "SHA-256: ${SHA256} | Size: ${SIZE_BYTES} bytes"
