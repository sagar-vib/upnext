#!/bin/bash
# One-time setup, on your Mac: creates the key that signs Upnext's Android releases and stores it
# in the repository's Actions secrets, so every APK that CI publishes installs over the last one.
# The key never touches the disk outside a temporary folder that's deleted afterwards.
set -euo pipefail

REPO=sagar-vib/upnext

if ! command -v gh > /dev/null; then
    echo "This needs the GitHub CLI: brew install gh, then gh auth login" >&2
    exit 1
fi
if gh secret list -R "$REPO" | grep -q '^ANDROID_KEYSTORE_BASE64'; then
    echo "The signing key is already set up. A new key would mean uninstalling Upnext from your phone once."
    exit 0
fi

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
password=$(openssl rand -hex 24)
openssl req -x509 -newkey rsa:4096 -sha256 -days 36500 -nodes -subj "/CN=Upnext" \
    -keyout "$dir/key.pem" -out "$dir/cert.pem" 2> /dev/null
openssl pkcs12 -export -name upnext -inkey "$dir/key.pem" -in "$dir/cert.pem" \
    -keypbe AES-256-CBC -certpbe AES-256-CBC -macalg sha256 \
    -passout "pass:$password" -out "$dir/upnext.p12"

base64 < "$dir/upnext.p12" | tr -d '\n' | gh secret set ANDROID_KEYSTORE_BASE64 -R "$REPO"
printf '%s' "$password" | gh secret set ANDROID_KEYSTORE_PASSWORD -R "$REPO"
gh workflow run android.yml -R "$REPO" --ref main
echo "Done. A signed build has started. In about 10 minutes, Upnext.apk is at"
echo "https://github.com/$REPO/releases/tag/android-latest"
