#!/usr/bin/env bash
set -euo pipefail

VERSION_NAME=""
VERSION_CODE=""
DRY_RUN=0
SKIP_GIT_PUSH=0
REPO="FernandoCamp/task-cart"
SIGNING_DIR="${TASKCART_SIGNING_DIR:-$HOME/taskcart-signing}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version|-v) VERSION_NAME="${2#v}"; shift 2 ;;
    --code|-c) VERSION_CODE="$2"; shift 2 ;;
    --repo|-r) REPO="$2"; shift 2 ;;
    --dry-run) DRY_RUN=1; shift ;;
    --skip-git-push) SKIP_GIT_PUSH=1; shift ;;
    --help|-h)
      echo "Usage: ./scripts/release.sh [--version 1.0.2] [--code 3] [--dry-run] [--skip-git-push]"
      exit 0
      ;;
    *) echo "Unknown arg: $1"; exit 1 ;;
  esac
done

export JAVA_HOME="${JAVA_HOME:-$HOME/.local/jdk-21}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$HOME/.local/bin:$PATH"

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
GRADLE_FILE="$REPO_ROOT/app/build.gradle.kts"
ENV_FILE="$SIGNING_DIR/.env"
KEYSTORE_FILE="$SIGNING_DIR/taskcart-release.jks"

[[ -x "$JAVA_HOME/bin/java" ]] || { echo "ERROR: JDK 21 not found at $JAVA_HOME"; exit 1; }
[[ -d "$ANDROID_HOME/platforms/android-36" ]] || { echo "ERROR: Android SDK platform-36 not found at $ANDROID_HOME"; exit 1; }
[[ -f "$ENV_FILE" ]] || { echo "ERROR: Signing .env not found at $ENV_FILE"; exit 1; }
[[ -f "$KEYSTORE_FILE" ]] || { echo "ERROR: Keystore not found at $KEYSTORE_FILE"; exit 1; }

# Load signing variables without echoing them
set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a
export KEYSTORE_PATH="$KEYSTORE_FILE"

CURRENT_CODE="$(grep -E '^\s*versionCode\s*=' "$GRADLE_FILE" | head -n1 | sed -E 's/.*=\s*([0-9]+).*/\1/')"
CURRENT_NAME="$(grep -E '^\s*versionName\s*=' "$GRADLE_FILE" | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')"

TARGET_CODE="$CURRENT_CODE"
TARGET_NAME="$CURRENT_NAME"

if [[ -n "$VERSION_NAME" || -n "$VERSION_CODE" ]]; then
  if [[ -z "$VERSION_CODE" ]]; then
    TARGET_CODE=$((CURRENT_CODE + 1))
  else
    TARGET_CODE="$VERSION_CODE"
  fi
  if [[ -n "$VERSION_NAME" ]]; then
    TARGET_NAME="$VERSION_NAME"
  fi
  sed -i -E "0,/versionCode\s*=\s*[0-9]+/s//versionCode = ${TARGET_CODE}/" "$GRADLE_FILE"
  sed -i -E "0,/versionName\s*=\s*\"[^\"]+\"/s//versionName = \"${TARGET_NAME}\"/" "$GRADLE_FILE"
  echo "Updated app/build.gradle.kts -> versionCode=${TARGET_CODE}, versionName=${TARGET_NAME}"
fi

TAG_NAME="v${TARGET_NAME}"
echo "Building TaskCart ${TAG_NAME} (versionCode=${TARGET_CODE})..."

START_TS=$(date +%s)
cd "$REPO_ROOT"
chmod +x ./gradlew
./gradlew assembleRelease -x lintVitalRelease --build-cache

APK_SOURCE="$REPO_ROOT/app/build/outputs/apk/release/app-release.apk"
[[ -f "$APK_SOURCE" ]] || { echo "ERROR: APK not found at $APK_SOURCE"; exit 1; }

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

cp "$APK_SOURCE" "$TMP_DIR/app-release.apk"
SHA256="$(sha256sum "$TMP_DIR/app-release.apk" | awk '{print $1}')"
APK_SIZE_MB="$(python3 -c "import os; print(f'{os.path.getsize(\"$TMP_DIR/app-release.apk\") / (1024*1024):.2f}')")"

cat <<EOF > "$TMP_DIR/version.json"
{
  "versionCode": ${TARGET_CODE},
  "versionName": "${TARGET_NAME}",
  "apkUrl": "https://github.com/${REPO}/releases/latest/download/app-release.apk",
  "sha256": "${SHA256}"
}
EOF

ELAPSED=$(( $(date +%s) - START_TS ))
echo ""
echo "Build ready in ${ELAPSED}s!"
echo "  APK size : ${APK_SIZE_MB} MB"
echo "  SHA-256  : ${SHA256}"
echo "  version  : ${TAG_NAME} (code ${TARGET_CODE})"

if [[ "$DRY_RUN" -eq 1 ]]; then
  echo "[DryRun] Skipping git push and GitHub Release upload."
  exit 0
fi

command -v gh >/dev/null 2>&1 || { echo "ERROR: gh CLI not found in PATH"; exit 1; }

if [[ "$SKIP_GIT_PUSH" -eq 0 ]]; then
  git add app/build.gradle.kts
  if ! git diff --cached --quiet; then
    git commit -m "chore(release): bump version to ${TARGET_NAME} (versionCode ${TARGET_CODE})"
  fi
  git tag -f "$TAG_NAME"
  git push origin master
fi

gh release create "$TAG_NAME" "$TMP_DIR/app-release.apk" "$TMP_DIR/version.json" \
  -R "$REPO" \
  --title "TaskCart ${TAG_NAME}" \
  --generate-notes

echo "Published: https://github.com/${REPO}/releases/tag/${TAG_NAME}"
