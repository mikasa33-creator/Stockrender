#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
APP_SERVER="${SCRIPT_DIR}/app/server.py"

if ! command -v python3 >/dev/null 2>&1; then
  echo "Error: python3 tidak ditemukan. Pasang dengan: sudo apt install python3 (atau dnf/pacman sesuai distro Anda)." >&2
  exit 1
fi

if [[ ! -f "$APP_SERVER" ]]; then
  echo "Error: file server tidak ditemukan di $APP_SERVER" >&2
  exit 1
fi

exec python3 "$APP_SERVER" "$@"
