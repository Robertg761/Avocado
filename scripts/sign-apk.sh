#!/usr/bin/env bash
set -euo pipefail
umask 077

# Never pass the password on the command line or make the keystore available to Gradle.
: "${DS_KEYSTORE_PASSWORD:?Missing signing password}"
: "${DS_KEYSTORE_PATH:?Missing PKCS12 path}"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
tools="$ANDROID_HOME/build-tools/36.0.0"
apk=$1
out=$2
mkdir -p "$(dirname "$out")"
"$tools/zipalign" -c -P 16 4 "$apk"
"$tools/apksigner" sign --ks "$DS_KEYSTORE_PATH" --ks-type PKCS12 --ks-key-alias daystride \
  --ks-pass env:DS_KEYSTORE_PASSWORD --key-pass env:DS_KEYSTORE_PASSWORD \
  --v4-signing-enabled false --out "$out" "$apk"

info=$("$tools/apksigner" verify --verbose --print-certs "$out")
cert=$(printf '%s\n' "$info" | awk '/^Signer #1 certificate SHA-256 digest:/ {print $NF}')
test "$cert" = "$(cat signing-certificate.sha256)" || { echo "Wrong signing certificate" >&2; exit 1; }
printf '%s\n' "$info"
"$tools/aapt" dump badging "$out" | sed -n '1p'
(cd "$(dirname "$out")" && shasum -a 256 "$(basename "$out")" > "$(basename "$out").sha256")
