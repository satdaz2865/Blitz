#!/usr/bin/env bash
# Packages the HTML edition as a sideloadable webOS TV app (.ipk).
#
# The game itself lives in ../HTML; this script only adds the webOS manifest and
# art, then builds a standard Debian-style .ipk with ar + tar. Set USE_ARES=1 to
# use LG's ares-package instead when it is installed.
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"

APP_ID="$(sed -n 's/^[[:space:]]*"id"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' appinfo.json)"
VERSION="$(sed -n 's/^[[:space:]]*"version"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' appinfo.json)"
: "${APP_ID:?could not read id from appinfo.json}"
: "${VERSION:?could not read version from appinfo.json}"

OUT="$ROOT/build"
APP="$OUT/app"
PKG="$OUT/pkgroot"
IPK_NAME="${APP_ID}_${VERSION}_all.ipk"

rm -rf "$OUT"
mkdir -p "$APP"
export COPYFILE_DISABLE=1

# The browser edition is the single source of truth for the game.
cp ../HTML/index.html ../HTML/app.js ../HTML/game.js ../HTML/font-data.js \
   ../HTML/audio-data.js ../HTML/styles.css "$APP/"
cp appinfo.json icon.png largeIcon.png splash.png "$APP/"

if [ "${USE_ARES:-0}" = "1" ] && command -v ares-package >/dev/null 2>&1; then
  ares-package "$APP" -o "$OUT"
else
  # Mirror the layout ares-package produces: the app under
  # usr/palm/applications/<id> and its packageinfo next to it.
  mkdir -p "$PKG/usr/palm/applications/$APP_ID" "$PKG/usr/palm/packages/$APP_ID"
  cp "$APP"/* "$PKG/usr/palm/applications/$APP_ID/"
  cat > "$PKG/usr/palm/packages/$APP_ID/packageinfo.json" <<EOF
{
  "id": "$APP_ID",
  "version": "$VERSION",
  "app": "$APP_ID"
}
EOF

  mkdir -p "$OUT/tar/control"
  printf 'Package: %s\nVersion: %s\nSection: misc\nPriority: optional\nArchitecture: all\nMaintainer: VIC Blitz\nDescription: VIC-20 Blitz for webOS TV\nwebOS-Package-Format-Version: 2\n' \
    "$APP_ID" "$VERSION" > "$OUT/tar/control/control"
  printf '2.0\n' > "$OUT/tar/debian-binary"
  ( cd "$OUT/tar/control" && tar -czf "$OUT/tar/control.tar.gz" . )
  ( cd "$PKG" && tar -czf "$OUT/tar/data.tar.gz" . )

  ( cd "$OUT/tar" && rm -f "$OUT/$IPK_NAME" && ar r "$OUT/$IPK_NAME" debian-binary control.tar.gz data.tar.gz )
fi

echo
echo "Built $OUT/$IPK_NAME"
echo "Install with: ares-install -d <device> \"$OUT/$IPK_NAME\""
