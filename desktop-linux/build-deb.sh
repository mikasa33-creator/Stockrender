#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "$SCRIPT_DIR/.." && pwd)"
VERSION="${1:-}"
OUT_DIR="${2:-$REPO_ROOT/dist-linux}"

if [[ -z "$VERSION" ]]; then
  GRADLE_FILE="$REPO_ROOT/app/build.gradle.kts"
  if [[ -f "$GRADLE_FILE" ]]; then
    VERSION="$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
  fi
fi

if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Error: versi tidak valid ('$VERSION'). Gunakan format MAJOR.MINOR.PATCH (mis. 0.2.1)." >&2
  exit 1
fi

if ! command -v dpkg-deb >/dev/null 2>&1; then
  echo "Error: dpkg-deb tidak ditemukan. Pasang paket dpkg terlebih dahulu." >&2
  exit 1
fi

PKG_NAME="stockrender"
STAGE_DIR="$(mktemp -d)"
trap 'rm -rf "$STAGE_DIR"' EXIT

PKG_ROOT="$STAGE_DIR/${PKG_NAME}_${VERSION}_all"
mkdir -p "$PKG_ROOT/DEBIAN" \
  "$PKG_ROOT/opt/stockrender" \
  "$PKG_ROOT/usr/bin" \
  "$PKG_ROOT/usr/share/applications" \
  "$PKG_ROOT/usr/share/icons/hicolor/scalable/apps" \
  "$OUT_DIR"

cp -r "$SCRIPT_DIR/app" "$PKG_ROOT/opt/stockrender/app"
rm -rf "$PKG_ROOT/opt/stockrender/app/__pycache__"
find "$PKG_ROOT/opt/stockrender/app" -name '*.pyc' -delete
cp "$SCRIPT_DIR/launch.sh" "$PKG_ROOT/opt/stockrender/launch.sh"
cp "$SCRIPT_DIR/stockrender.svg" "$PKG_ROOT/opt/stockrender/stockrender.svg"
chmod 0755 "$PKG_ROOT/opt/stockrender/launch.sh" "$PKG_ROOT/opt/stockrender/app/server.py"

cat > "$PKG_ROOT/usr/bin/stockrender" <<'EOF'
#!/usr/bin/env bash
exec /opt/stockrender/launch.sh "$@"
EOF
chmod 0755 "$PKG_ROOT/usr/bin/stockrender"

cp "$SCRIPT_DIR/stockrender.svg" "$PKG_ROOT/usr/share/icons/hicolor/scalable/apps/stockrender.svg"
sed "s|^Exec=.*|Exec=/usr/bin/stockrender|" "$SCRIPT_DIR/stockrender.desktop" \
  > "$PKG_ROOT/usr/share/applications/stockrender.desktop"

cat > "$PKG_ROOT/DEBIAN/control" <<EOF
Package: ${PKG_NAME}
Version: ${VERSION}
Section: graphics
Priority: optional
Architecture: all
Depends: python3
Recommends: chromium | google-chrome-stable | brave-browser
Maintainer: StockRender Maintainers <aeckerman33@gmail.com>
Description: StockRender Desktop companion for Adobe Stock contributors
 Offline Linux desktop toolkit providing H-60 market research, anti-similar
 SEO brief generation, 2D tiled image upscaling, batch QC with similarity
 detection and Adobe Stock CSV export, and a sandboxed HTML animation preview.
EOF

cat > "$PKG_ROOT/DEBIAN/postinst" <<'EOF'
#!/bin/sh
set -e
if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database /usr/share/applications >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  gtk-update-icon-cache -f -t /usr/share/icons/hicolor >/dev/null 2>&1 || true
fi
EOF
chmod 0755 "$PKG_ROOT/DEBIAN/postinst"

DEB_PATH="$OUT_DIR/${PKG_NAME}_${VERSION}_all.deb"
dpkg-deb --build --root-owner-group "$PKG_ROOT" "$DEB_PATH"
echo "Paket .deb berhasil dibuat: $DEB_PATH"
