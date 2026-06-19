#!/usr/bin/env bash
set -euo pipefail

APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"

if [[ ! -f "$APK" ]]; then
  echo "APK not found: $APK" >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

unzip -q "$APK" "classes*.dex" -d "$TMP_DIR"

COUNT=0
while IFS= read -r dex; do
  COUNT=$((COUNT + 1))
  echo "  $(basename "$dex")"
done < <(find "$TMP_DIR" -name 'classes*.dex' | sort)

echo "APK: $APK"
echo "Dex count: $COUNT"

if [[ "$COUNT" -ne 1 ]]; then
  echo "ERROR: expected exactly one classes.dex, found $COUNT" >&2
  exit 1
fi

echo "OK: single classes.dex verified"
