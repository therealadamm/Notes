#!/usr/bin/env bash
# Makes a private signing key for the Android app, in a new folder next to where you run it.
# Needs only openssl, which comes with macOS, Linux and Git for Windows (Git Bash).
set -euo pipefail
umask 077
export MSYS_NO_PATHCONV=1
dir=notes-signing-key
[ ! -e "$dir" ] || { echo "$dir already exists. Nothing was changed."; exit 1; }
mkdir "$dir"
cd "$dir"
trap 'rm -f k.pem c.pem' EXIT

PW=$(openssl rand -hex 24)
export PW
openssl req -x509 -newkey rsa:4096 -sha256 -days 18250 -subj "/CN=Notes" -keyout k.pem -out c.pem -passout env:PW 2>/dev/null
openssl pkcs12 -export -name notes -inkey k.pem -in c.pem -passin env:PW -passout env:PW -out notes.p12
printf %s "$PW" > SIGNING_KEY_PASSWORD.txt
openssl base64 -A -in notes.p12 -out SIGNING_KEY_BASE64.txt

echo "Done. Your key is in the folder: $(pwd)"
echo "Don't share these files or put them in a chat."
