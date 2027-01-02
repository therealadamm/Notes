#!/usr/bin/env bash
# Signs a release APK: sign.sh <unsigned.apk> <signing-history.bin> <out.apk>
# The key comes from SIGNING_KEY_BASE64 and SIGNING_KEY_PASSWORD. The history file holds no secrets: it is
# the old key's signed statement that the new key replaces it, which is what lets phones update normally.
set -euo pipefail
in=$1 history=$2 out=$3
: "${SIGNING_KEY_BASE64:?Add the SIGNING_KEY_BASE64 secret in the repository settings}"
: "${SIGNING_KEY_PASSWORD:?Add the SIGNING_KEY_PASSWORD secret in the repository settings}"
apksigner=${APKSIGNER:-$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)}

key=$(mktemp)
trap 'rm -f "$key"' EXIT
printf %s "$SIGNING_KEY_BASE64" | base64 -d > "$key"

args=(--ks "$key" --ks-type PKCS12 --ks-pass env:SIGNING_KEY_PASSWORD --min-sdk-version 31)
if [ -f "$history" ]; then
  # v1 and v2 signatures can't carry a key change, and Android 12+ doesn't need them.
  args+=(--lineage "$history" --v1-signing-enabled false --v2-signing-enabled false)
  # Without this, Android 12 would still be given the old key.
  help=$("$apksigner" sign --help 2>&1 || true)
  if [[ $help == *rotation-min-sdk-version* ]]; then args+=(--rotation-min-sdk-version 28); fi
elif [ "${GITHUB_REPOSITORY:-}" = therealadamm/Notes ]; then
  echo "$history is missing. Without it phones would refuse the update." >&2
  exit 1
fi
"$apksigner" sign "${args[@]}" --out "$out" "$in"

# Never publish something signed with the old key that was public.
certs=$("$apksigner" verify --print-certs --min-sdk-version 31 "$out")
echo "$certs" | grep -i 'SHA-256'
if echo "$certs" | grep -qi 86271f81f8307f37fa66d92ced2762b9e39460fe92b3503aa2e0381f04844287; then
  echo "Signed with the old public key. Stopping." >&2
  exit 1
fi
