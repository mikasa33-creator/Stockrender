#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
INSTALL_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/stockrender"
BIN_DIR="$HOME/.local/bin"
APPS_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
ICON_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/icons/hicolor/scalable/apps"

usage() {
  cat <<'EOF'
Pemakaian:
  ./install.sh                    Pasang StockRender Desktop (mode lokal/offline)
  ./install.sh --waydroid <apk>   Pasang APK Android StockRender ke Waydroid di Linux
  ./install.sh --help             Tampilkan bantuan
EOF
}

if [[ "${1:-}" == "--help" || "${1:-}" == "-h" ]]; then
  usage
  exit 0
fi

if [[ "${1:-}" == "--waydroid" ]]; then
  APK_PATH="${2:-}"
  if [[ -z "$APK_PATH" || ! -f "$APK_PATH" ]]; then
    echo "Error: berikan path file APK yang valid. Contoh: ./install.sh --waydroid StockRender-v0.2.1-debug.apk" >&2
    exit 1
  fi
  if ! command -v waydroid >/dev/null 2>&1; then
    echo "Error: Waydroid belum terpasang di PC Linux ini." >&2
    echo "Panduan resmi: https://docs.waydro.id/" >&2
    exit 1
  fi
  echo "Memasang $APK_PATH ke Waydroid..."
  waydroid app install "$APK_PATH"
  echo "Selesai! Buka StockRender dari menu aplikasi atau jalankan: waydroid app launch com.aistudio.stockrender.vxkmpq"
  echo "Tip Ivy Bridge: Pada mode AUTO, StockRender otomatis memakai CPU Ubin Aman jika Vulkan Waydroid tidak lengkap."
  exit 0
fi

if ! command -v python3 >/dev/null 2>&1; then
  echo "Error: python3 diperlukan untuk menjalankan StockRender Desktop." >&2
  echo "Pasang python3 terlebih dahulu (mis. sudo apt install python3)." >&2
  exit 1
fi

echo "Memasang StockRender Desktop ke $INSTALL_DIR ..."
mkdir -p "$INSTALL_DIR" "$BIN_DIR" "$APPS_DIR" "$ICON_DIR"

rm -rf "$INSTALL_DIR/app"
cp -r "$SCRIPT_DIR/app" "$INSTALL_DIR/app"
rm -rf "$INSTALL_DIR/app/__pycache__"
find "$INSTALL_DIR/app" -name '*.pyc' -delete
cp "$SCRIPT_DIR/launch.sh" "$INSTALL_DIR/launch.sh"
cp "$SCRIPT_DIR/stockrender.svg" "$INSTALL_DIR/stockrender.svg"
chmod +x "$INSTALL_DIR/launch.sh" "$INSTALL_DIR/app/server.py"

cat > "$BIN_DIR/stockrender" <<EOF
#!/usr/bin/env bash
exec "$INSTALL_DIR/launch.sh" "\$@"
EOF
chmod +x "$BIN_DIR/stockrender"

cp "$SCRIPT_DIR/stockrender.svg" "$ICON_DIR/stockrender.svg"

sed "s|^Exec=.*|Exec=$BIN_DIR/stockrender|" "$SCRIPT_DIR/stockrender.desktop" > "$APPS_DIR/stockrender.desktop"

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APPS_DIR" >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  gtk-update-icon-cache -f -t "${XDG_DATA_HOME:-$HOME/.local/share}/icons/hicolor" >/dev/null 2>&1 || true
fi

echo ""
echo "StockRender Desktop berhasil dipasang!"
echo "- Jalankan dari menu aplikasi Linux (cari 'StockRender'), atau"
echo "- Jalankan dari terminal: stockrender"
if [[ ":$PATH:" != *":$BIN_DIR:"* ]]; then
  echo "Catatan: tambahkan $BIN_DIR ke PATH Anda bila perintah 'stockrender' belum dikenali."
fi
