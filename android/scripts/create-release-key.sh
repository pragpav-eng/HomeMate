#!/bin/bash
# Creates the key that signs HomeMate releases and records it in local.properties.
# Run it yourself, so that only you know the password.
set -euo pipefail

android_dir="$(cd "$(dirname "$0")/.." && pwd)"
store="${KEYSTORE:-$HOME/homemate-release.jks}"
properties="${PROPERTIES:-$android_dir/local.properties}"
keytool="/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool"
[ -x "$keytool" ] || keytool=keytool

if [ -e "$store" ]; then
  echo "A key already exists at $store. It was left as it is."
  exit 1
fi
if grep -q '^RELEASE_STORE_' "$properties" 2>/dev/null; then
  echo "$properties already has release key settings. Nothing was changed."
  exit 1
fi

read -r -s -p "Choose a password (8+ letters and numbers): " password; echo
read -r -s -p "Type it again: " again; echo
if [ "$password" != "$again" ]; then echo "The passwords differ. Try again."; exit 1; fi
if ! [[ "$password" =~ ^[A-Za-z0-9]{8,}$ ]]; then
  echo "Use at least 8 characters, letters and numbers only."
  exit 1
fi

echo "Next, some details. They are visible to anyone who has the app."
PASSWORD="$password" "$keytool" -genkeypair -keystore "$store" -alias homemate \
  -keyalg RSA -keysize 2048 -validity 10000 -storepass:env PASSWORD -keypass:env PASSWORD
chmod 600 "$store"

[ -f "$properties" ] && [ -n "$(tail -c 1 "$properties")" ] && echo >> "$properties"
cat >> "$properties" <<PROPERTIES
RELEASE_STORE_FILE=$store
RELEASE_STORE_PASSWORD=$password
RELEASE_KEY_ALIAS=homemate
RELEASE_KEY_PASSWORD=$password
PROPERTIES

echo
echo "Done. Key saved to $store"
echo "Back up that file, and keep the password in a password manager."
