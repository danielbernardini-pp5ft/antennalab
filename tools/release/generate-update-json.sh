#!/usr/bin/env bash
# Gera o manifesto update.json publicado na GitHub Release.
# Uso:
#   generate-update-json.sh <versionCode> <versionName> <tag> <repo> <apk_path> <output_path> [release_notes]
set -euo pipefail

if [ "$#" -lt 6 ]; then
  echo "Uso: $0 <versionCode> <versionName> <tag> <repo> <apk_path> <output_path> [release_notes]" >&2
  exit 2
fi

VERSION_CODE="$1"
VERSION_NAME="$2"
TAG="$3"
REPO="$4"
APK_PATH="$5"
OUTPUT_PATH="$6"
NOTES="${7:-}"

if ! printf '%s' "$VERSION_CODE" | grep -Eq '^[0-9]+$'; then
  echo "versionCode inválido: $VERSION_CODE" >&2
  exit 2
fi
if [ ! -f "$APK_PATH" ]; then
  echo "APK não encontrado: $APK_PATH" >&2
  exit 2
fi

SIZE_BYTES=$(wc -c < "$APK_PATH" | tr -d ' ')
SHA256=$(sha256sum "$APK_PATH" | awk '{print $1}')
APK_NAME="antennalab-${VERSION_NAME}.apk"
APK_URL="https://github.com/${REPO}/releases/download/${TAG}/${APK_NAME}"
PUBLISHED_AT=$(date -u +%Y-%m-%dT%H:%M:%SZ)

# Escapa aspas e barras invertidas para JSON.
json_escape() {
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' | tr '\n' ' ' | sed -e 's/[[:space:]]*$//'
}

NOTES_ESCAPED=$(json_escape "$NOTES")

cat > "$OUTPUT_PATH" <<EOF
{
  "versionCode": ${VERSION_CODE},
  "versionName": "${VERSION_NAME}",
  "apkUrl": "${APK_URL}",
  "sha256": "${SHA256}",
  "sizeBytes": ${SIZE_BYTES},
  "releaseNotes": "${NOTES_ESCAPED}",
  "publishedAt": "${PUBLISHED_AT}"
}
EOF

echo "Manifesto gerado: $OUTPUT_PATH"
echo "APK: $APK_NAME ($SIZE_BYTES bytes)"
echo "SHA-256: $SHA256"
