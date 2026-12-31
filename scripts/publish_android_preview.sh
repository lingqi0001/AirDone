#!/usr/bin/env bash
# Publish a locally built & signed preview APK to the public releases repo
# without pushing source code or consuming GitHub Actions minutes.
#
# Optional localized release notes:
#   NOTES_BY_LOCALE_FILE=/path/to/notes.json ./scripts/publish_android_preview.sh "Fallback note"
# Or per-locale env vars (supported app locales: en, zh-Hans, zh-Hant, ja, es, ko, it, fr, ar, nl, de):
#   NOTES_EN="..." NOTES_ZH_HANS="..." NOTES_ZH_HANT="..." ./scripts/publish_android_preview.sh
set -euo pipefail

REPO="${UPDATE_REPO:-lingqi0001/Reminders-on-Android}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GRADLE_FILE="$ROOT/todo/build.gradle.kts"
UNSIGNED_APK="$ROOT/todo/build/outputs/apk/release/todo-release-unsigned.apk"
NOTES="${1:-Preview release built locally.}"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.1.12297006}"
export PATH="/opt/homebrew/opt/rustup/bin:$HOME/.cargo/bin:$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:/opt/homebrew/bin:$PATH"

VERSION_CODE="$(sed -nE 's/.*phoneVersionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' "$GRADLE_FILE" | head -n 1)"
VERSION_NAME="$(sed -nE 's/.*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
test -n "$VERSION_CODE" && test -n "$VERSION_NAME"
TAG="v${VERSION_NAME}"
ASSET_NAME="chrono-reminders-${VERSION_NAME}-${VERSION_CODE}.apk"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
    (cd "$ROOT" && ./gradlew :todo:assembleRelease)
fi

BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -mindepth 1 -type d | sort | tail -n 1)"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
ALIGNED_APK="$TMP_DIR/aligned.apk"
SIGNED_APK="$TMP_DIR/$ASSET_NAME"

"$ZIPALIGN" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"

if [ -f "$HOME/.todo-signing/signing.properties" ]; then
    KS="$(grep '^storeFile=' "$HOME/.todo-signing/signing.properties" | cut -d= -f2-)"
    ALIAS="$(grep '^keyAlias=' "$HOME/.todo-signing/signing.properties" | cut -d= -f2-)"
    STORE_PASS="$(grep '^storePassword=' "$HOME/.todo-signing/signing.properties" | cut -d= -f2-)"
    KEY_PASS="$(grep '^keyPassword=' "$HOME/.todo-signing/signing.properties" | cut -d= -f2-)"
else
    KS="$HOME/.todo-signing/chrono-reminders-debug.jks"
    ALIAS="chrono_reminders"
    STORE_PASS="$(grep '^CHRONO_REMINDERS_KS_PASS=' "$ROOT/todo/local.properties" | cut -d= -f2-)"
    KEY_PASS="$STORE_PASS"
fi

test -f "$KS" && test -n "$STORE_PASS" && test -n "$KEY_PASS"

CHRONO_STORE_PASS="$STORE_PASS" CHRONO_KEY_PASS="$KEY_PASS" "$APKSIGNER" sign \
    --ks "$KS" \
    --ks-key-alias "$ALIAS" \
    --ks-pass env:CHRONO_STORE_PASS \
    --key-pass env:CHRONO_KEY_PASS \
    --out "$SIGNED_APK" \
    "$ALIGNED_APK"

"$APKSIGNER" verify "$SIGNED_APK" >/dev/null
SHA256="$(shasum -a 256 "$SIGNED_APK" | awk '{print $1}')"
SIZE_BYTES="$(stat -f%z "$SIGNED_APK")"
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
env_keys = [
    ("en", "NOTES_EN"),
    ("zh-Hans", "NOTES_ZH_HANS"),
    ("zh-Hant", "NOTES_ZH_HANT"),
    ("ja", "NOTES_JA"),
    ("es", "NOTES_ES"),
    ("ko", "NOTES_KO"),
    ("it", "NOTES_IT"),
    ("fr", "NOTES_FR"),
    ("ar", "NOTES_AR"),
    ("nl", "NOTES_NL"),
    ("de", "NOTES_DE"),
]
for tag, env_name in env_keys:
    val = os.environ.get(env_name, "").strip()
    if val:
        mapping[tag] = val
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
    gh release upload "$TAG" "$SIGNED_APK" --repo "$REPO" --clobber
    gh release edit "$TAG" --repo "$REPO" --title "Chrono Reminders ${TAG} (${VERSION_CODE})" --notes-file "$RELEASE_NOTES_TMP"
else
    gh release create "$TAG" "$SIGNED_APK" --repo "$REPO" --title "Chrono Reminders ${TAG} (${VERSION_CODE})" --notes-file "$RELEASE_NOTES_TMP"
fi

CLONE_DIR="$TMP_DIR/repo"
gh repo clone "$REPO" "$CLONE_DIR" -- --depth 1
python3 - "$CLONE_DIR/update.json" "$VERSION_CODE" "$VERSION_NAME" "$TAG" "$APK_URL" "$SHA256" "$SIZE_BYTES" "$NOTES" "$NOTES_JSON_TMP" "$PUBLISHED_AT" <<'PY'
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

git -C "$CLONE_DIR" add update.json
if [ ! -f "$CLONE_DIR/README.md" ]; then
    cat > "$CLONE_DIR/README.md" <<EOF
# Chrono Reminders for Android (Preview Releases)

Public distribution repository for signed preview APKs of Chrono Reminders on Android.

## Latest Preview
- Version: **${VERSION_NAME}** (\`versionCode: ${VERSION_CODE}\`)
- Download: [${ASSET_NAME}](${APK_URL})
- SHA-256: \`${SHA256}\`
EOF
    git -C "$CLONE_DIR" add README.md
fi
if ! git -C "$CLONE_DIR" diff --cached --quiet; then
    git -C "$CLONE_DIR" commit -m "Publish ${TAG} (${VERSION_CODE})"
    git -C "$CLONE_DIR" push origin HEAD:main
fi

echo "Published ${TAG} (${VERSION_CODE}) to https://github.com/${REPO}/releases/tag/${TAG}"
