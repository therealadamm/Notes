set -euo pipefail
APKSIGNER=${APKSIGNER:-$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)}
export APKSIGNER
OLD_COMMIT=b3f4c652a580ae15df48e5b75b9feb856cd3f194
T=${T:-$(mktemp -d)}
# The old key, from the last public commit that had it
old_key() {
  git cat-file -e "$OLD_COMMIT" 2>/dev/null || git fetch -q --depth 1 origin "$OLD_COMMIT"
  git show "$OLD_COMMIT:app/catat.jks" > "$T/old.jks"
  git show "$OLD_COMMIT:app/build.gradle.kts" | sed -n 's/.*storePassword = "\(.*\)".*/\1/p' > "$T/old.pw"
}
# history_for <new key> <its password, apksigner style> <out>
# The old key keeps the permission right because Android checks it when the app redeclares its own permission.
history_for() {
  "$APKSIGNER" rotate --out "$3" \
    --old-signer --ks "$T/old.jks" --ks-pass "file:$T/old.pw" --set-rollback false --set-shared-uid false --set-permission true --set-auth false \
    --new-signer --ks "$1" --ks-pass "$2"
}
