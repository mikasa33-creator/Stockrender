#!/usr/bin/env bash
set -euo pipefail

INSTALL_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/stockrender"
BIN_FILE="$HOME/.local/bin/stockrender"
DESKTOP_FILE="${XDG_DATA_HOME:-$HOME/.local/share}/applications/stockrender.desktop"
ICON_FILE="${XDG_DATA_HOME:-$HOME/.local/share}/icons/hicolor/scalable/apps/stockrender.svg"

rm -rf "$INSTALL_DIR" "$BIN_FILE" "$DESKTOP_FILE" "$ICON_FILE"

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "${XDG_DATA_HOME:-$HOME/.local/share}/applications" >/dev/null 2>&1 || true
fi

echo "StockRender Desktop berhasil dihapus dari akun Linux Anda."
