. .github/key-switch-lib.sh
old_key
mkdir -p t
unsigned=${1:-app/build/outputs/apk/release/app-release-unsigned.apk}
curl -fsSL -o t/current.apk https://github.com/therealadamm/Notes/releases/latest/download/Notes.apk
for who in new stranger; do
  (mkdir "$T/$who" && cd "$T/$who" && bash "$OLDPWD/make-signing-key.sh" > /dev/null)
  k=$T/$who/notes-signing-key
  history_for "$k/notes.p12" "file:$k/SIGNING_KEY_PASSWORD.txt" "$T/$who.bin"
  SIGNING_KEY_BASE64=$(cat "$k/SIGNING_KEY_BASE64.txt") SIGNING_KEY_PASSWORD=$(cat "$k/SIGNING_KEY_PASSWORD.txt") \
    bash .github/sign.sh "$unsigned" "$T/$who.bin" "t/$who.apk"
done
"$APKSIGNER" sign --ks "$T/old.jks" --ks-pass "file:$T/old.pw" --min-sdk-version 31 --out t/oldkey.apk "$unsigned"
"$APKSIGNER" lineage --in t/new.apk --print-certs -v
