#!/usr/bin/env python3
"""Local-only launcher server for StockRender Desktop (Linux).

Binds strictly to 127.0.0.1 on an ephemeral port, serves static assets from
this directory without directory listing or path traversal, and opens a
dedicated Chromium/Chrome/Brave/Edge app window when available.

Includes automatic detection & safe OpenGL / Software fallback for PCs with
incomplete Vulkan drivers (such as Intel Ivy Bridge / HD Graphics 2500/4000).
"""

from __future__ import annotations

import argparse
import functools
import http.server
import json
import os
import re
import shutil
import signal
import socketserver
import subprocess
import sys
import threading
import webbrowser
from pathlib import Path
from typing import Dict, List, Optional

APP_DIR = Path(__file__).resolve().parent

BROWSER_CANDIDATES = (
    "chromium",
    "chromium-browser",
    "google-chrome",
    "google-chrome-stable",
    "brave-browser",
    "microsoft-edge",
    "vivaldi",
    "ungoogled-chromium",
)

# Intel Gen7 Ivy Bridge PCI device IDs (HD Graphics 2500/4000 / P4000 / GT1 / GT2)
IVY_BRIDGE_INTEL_PCI_IDS = frozenset({
    "0152", "0156", "015a",
    "0162", "0166", "016a",
})

IVY_BRIDGE_REGEX = re.compile(
    r"(ivy\s*bridge|hd\s*graphics\s*(2500|4000|p4000)|gen\s*7|xeon.*e3-12\d\dv2|3rd\s*gen.*intel)",
    re.IGNORECASE,
)

# Active runtime state exposed via local-only GET /api/system-info
SYSTEM_INFO: Dict[str, object] = {
    "gpuSummary": "Auto",
    "incompleteVulkan": False,
    "renderMode": "auto",
    "renderModeLabel": "Auto",
    "reason": "",
}


# In-memory buffer for the HTML Studio sandbox iframe (strictly loopback, zero disk writes).
_SANDBOX_LOCK = threading.Lock()
_SANDBOX_HTML: bytes = b"<!doctype html><html><body style='margin:0;background:#0a0b0e'></body></html>"
_MAX_SANDBOX_BYTES = 512 * 1024


def _strip_hex_prefix(value: str) -> str:
    return value[2:] if value.startswith("0x") else value


def detect_gpu_profile() -> Dict[str, object]:
    """Detect Intel Ivy Bridge / older Gen7 GPUs where Mesa ANV Vulkan is incomplete."""
    gpu_labels: List[str] = []
    incomplete_vulkan = False
    reason = ""

    # 1. Inspect Linux sysfs DRM vendor/device IDs (no subprocess needed).
    drm_root = Path("/sys/class/drm")
    if drm_root.is_dir():
        for dev_dir in sorted(drm_root.glob("card[0-9]*/device")):
            vendor_file = dev_dir / "vendor"
            device_file = dev_dir / "device"
            if not (vendor_file.is_file() and device_file.is_file()):
                continue
            try:
                vendor = vendor_file.read_text(encoding="utf-8", errors="ignore").strip().lower()
                device = device_file.read_text(encoding="utf-8", errors="ignore").strip().lower()
            except OSError:
                continue
            vendor_hex = _strip_hex_prefix(vendor)
            device_hex = _strip_hex_prefix(device)
            if vendor_hex == "8086":
                if device_hex in IVY_BRIDGE_INTEL_PCI_IDS:
                    gpu_labels.append(f"Intel Ivy Bridge (0x{device_hex})")
                    incomplete_vulkan = True
                    reason = "GPU Intel Ivy Bridge terdeteksi (Vulkan Mesa ANV tidak lengkap)."
                else:
                    gpu_labels.append(f"Intel GPU (0x{device_hex})")
            elif vendor_hex == "10de":
                gpu_labels.append(f"NVIDIA GPU (0x{device_hex})")
            elif vendor_hex == "1002":
                gpu_labels.append(f"AMD GPU (0x{device_hex})")
            elif vendor_hex == "1af4":
                gpu_labels.append(f"VirtIO GPU (0x{device_hex})")

    # 2. Optional lspci fallback for clearer GPU naming & Gen7 detection.
    if shutil.which("lspci"):
        try:
            proc = subprocess.run(
                ["lspci"],
                capture_output=True,
                text=True,
                timeout=2,
                check=False,
            )
            for line in proc.stdout.splitlines():
                lower = line.lower()
                if "vga" not in lower and "3d" not in lower and "display" not in lower:
                    continue
                if IVY_BRIDGE_REGEX.search(line):
                    incomplete_vulkan = True
                    reason = "GPU Intel Ivy Bridge / HD 2500–4000 terdeteksi (Vulkan parsial)."
                    if not any("Ivy Bridge" in lbl for lbl in gpu_labels):
                        gpu_labels.insert(0, "Intel Ivy Bridge")
                elif not gpu_labels:
                    gpu_labels.append(line.split(": ", 1)[-1].strip())
        except (OSError, subprocess.SubprocessError):
            pass

    return {
        "gpuSummary": ", ".join(gpu_labels) if gpu_labels else "GPU Linux Standar",
        "incompleteVulkan": incomplete_vulkan,
        "reason": reason,
    }


def resolve_render_mode(requested: str, profile: Dict[str, object]) -> str:
    req = requested.strip().lower()
    if req in ("gl", "opengl", "compat"):
        return "gl"
    if req in ("software", "cpu", "swiftshader"):
        return "software"
    if req == "vulkan":
        return "vulkan"
    # Auto: switch to classic OpenGL ANGLE path when incomplete Vulkan (Ivy Bridge) is detected.
    if profile.get("incompleteVulkan"):
        return "gl"
    # Even on unknown older Intel GPUs, avoid broken experimental Vulkan-on-ANGLE flags.
    return "default"


def build_browser_gpu_flags(render_mode: str) -> List[str]:
    if render_mode == "gl":
        return [
            "--disable-features=Vulkan,DefaultANGLEVulkan,VulkanFromANGLE,SkiaGraphite",
            "--use-gl=angle",
            "--use-angle=gl",
        ]
    if render_mode == "software":
        return [
            "--disable-gpu",
            "--disable-gpu-compositing",
            "--disable-features=Vulkan,DefaultANGLEVulkan,VulkanFromANGLE,SkiaGraphite",
            "--enable-unsafe-swiftshader",
        ]
    if render_mode == "vulkan":
        return [
            "--enable-features=Vulkan",
        ]
    return [
        "--disable-features=DefaultANGLEVulkan,VulkanFromANGLE,SkiaGraphite",
    ]


def render_mode_label(render_mode: str) -> str:
    return {
        "gl": "OpenGL Aman (Vulkan OFF)",
        "software": "Software CPU (Anti-Crash)",
        "vulkan": "Vulkan (Paksa Aktif)",
        "default": "Auto Aman (Tanpa ANGLE Vulkan)",
    }.get(render_mode, render_mode)


class StockRenderRequestHandler(http.server.SimpleHTTPRequestHandler):
    """Static handler with strict security headers, no directory listings, and local API."""

    extensions_map = {
        **http.server.SimpleHTTPRequestHandler.extensions_map,
        ".js": "application/javascript; charset=utf-8",
        ".mjs": "application/javascript; charset=utf-8",
        ".css": "text/css; charset=utf-8",
        ".html": "text/html; charset=utf-8",
        ".svg": "image/svg+xml",
        ".json": "application/json; charset=utf-8",
    }

    def _send_security_headers(self, is_sandbox: bool = False) -> None:
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Cache-Control", "no-store")
        if is_sandbox:
            # Dedicated CSP for the sandboxed iframe (allow-scripts without allow-same-origin)
            # so user HTML/JS animations execute cleanly with zero access to host or network.
            csp = (
                "default-src 'none'; "
                "script-src 'unsafe-inline'; "
                "style-src 'unsafe-inline'; "
                "img-src data: blob:; "
                "media-src blob:; "
                "connect-src 'none'; "
                "object-src 'none'; "
                "base-uri 'none';"
            )
        else:
            csp = (
                "default-src 'self' data: blob:; "
                "script-src 'self'; "
                "style-src 'self' 'unsafe-inline'; "
                "img-src 'self' data: blob:; "
                "media-src 'self' blob:; "
                "frame-src 'self' blob: data:; "
                "connect-src 'self'; "
                "object-src 'none'; "
                "base-uri 'none';"
            )
        self.send_header("Content-Security-Policy", csp)

    def end_headers(self) -> None:
        route = self.path.split("?", 1)[0]
        self._send_security_headers(is_sandbox=(route == "/sandbox/preview"))
        super().end_headers()

    def do_GET(self):
        global _SANDBOX_HTML
        route = self.path.split("?", 1)[0]
        if route == "/api/system-info":
            payload = json.dumps(SYSTEM_INFO, ensure_ascii=False).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        if route == "/sandbox/preview":
            with _SANDBOX_LOCK:
                payload = _SANDBOX_HTML
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)
            return
        super().do_GET()

    def do_POST(self):
        global _SANDBOX_HTML
        route = self.path.split("?", 1)[0]
        if route != "/api/sandbox-preview":
            self.send_error(404, "Not found")
            return
        if self.headers.get("X-StockRender-Local") != "1":
            self.send_error(403, "Forbidden")
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            self.send_error(400, "Invalid Content-Length")
            return
        if length < 0 or length > _MAX_SANDBOX_BYTES:
            self.send_error(413, "Payload too large")
            return
        body = self.rfile.read(length)
        with _SANDBOX_LOCK:
            _SANDBOX_HTML = body
        ok = b'{"ok":true}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(ok)))
        self.end_headers()
        self.wfile.write(ok)

    def list_directory(self, path: str | os.PathLike[str]):
        self.send_error(404, "Not found")
        return None

    def log_message(self, format: str, *args) -> None:
        if os.environ.get("STOCKRENDER_DEBUG") == "1":
            super().log_message(format, *args)


class LocalThreadingTCPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def find_app_browser() -> Optional[str]:
    for name in BROWSER_CANDIDATES:
        resolved = shutil.which(name)
        if resolved:
            return resolved
    return None


def launch_ui(url: str, render_mode: str) -> Optional[subprocess.Popen[bytes]]:
    browser = find_app_browser()
    if browser:
        profile_dir = Path(os.environ.get("XDG_CACHE_HOME", Path.home() / ".cache")) / "stockrender-desktop"
        profile_dir.mkdir(parents=True, exist_ok=True)
        cmd = [
            browser,
            f"--app={url}",
            f"--user-data-dir={profile_dir}",
            "--class=StockRender",
            "--no-first-run",
            "--no-default-browser-check",
            "--window-size=1280,820",
            *build_browser_gpu_flags(render_mode),
        ]
        env = os.environ.copy()
        if render_mode == "gl":
            env.setdefault("LIBGL_DRI3_DISABLE", "0")
        elif render_mode == "software":
            env["LIBGL_ALWAYS_SOFTWARE"] = "1"
        try:
            return subprocess.Popen(
                cmd,
                env=env,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
        except OSError:
            pass

    if shutil.which("xdg-open"):
        try:
            subprocess.Popen(
                ["xdg-open", url],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            return None
        except OSError:
            pass

    webbrowser.open(url)
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description="StockRender Desktop (Linux)")
    parser.add_argument("--port", type=int, default=0, help="Port lokal (default: otomatis)")
    parser.add_argument("--no-browser", action="store_true", help="Jalankan server tanpa membuka jendela")
    parser.add_argument(
        "--render-mode",
        choices=("auto", "gl", "software", "vulkan"),
        default=os.environ.get("STOCKRENDER_RENDER_MODE", "auto"),
        help="Mode grafis Chromium (default: auto; otomatis OpenGL aman di Intel Ivy Bridge)",
    )
    parser.add_argument(
        "--compat",
        action="store_true",
        help="Pintasan --render-mode gl (nonaktifkan Vulkan, gunakan OpenGL aman untuk Ivy Bridge)",
    )
    parser.add_argument(
        "--software",
        action="store_true",
        help="Pintasan --render-mode software (render CPU penuh, bebas crash GPU)",
    )
    args = parser.parse_args()

    requested_mode = args.render_mode
    if args.software:
        requested_mode = "software"
    elif args.compat:
        requested_mode = "gl"

    profile = detect_gpu_profile()
    active_mode = resolve_render_mode(requested_mode, profile)
    SYSTEM_INFO.update({
        "gpuSummary": profile["gpuSummary"],
        "incompleteVulkan": profile["incompleteVulkan"],
        "renderMode": active_mode,
        "renderModeLabel": render_mode_label(active_mode),
        "reason": profile["reason"] or (
            "Mode dipilih manual oleh pengguna." if requested_mode != "auto" else "Jalur grafis aman aktif."
        ),
    })

    handler = functools.partial(StockRenderRequestHandler, directory=str(APP_DIR))
    with LocalThreadingTCPServer(("127.0.0.1", args.port), handler) as server:
        actual_port = server.server_address[1]
        url = f"http://127.0.0.1:{actual_port}/index.html"
        print(f"StockRender Desktop berjalan di {url}", flush=True)
        print(
            f"GPU: {SYSTEM_INFO['gpuSummary']} | Mode Render: {SYSTEM_INFO['renderModeLabel']}",
            flush=True,
        )

        stop_event = threading.Event()

        def handle_signal(_signum: int, _frame) -> None:
            stop_event.set()
            threading.Thread(target=server.shutdown, daemon=True).start()

        signal.signal(signal.SIGINT, handle_signal)
        signal.signal(signal.SIGTERM, handle_signal)

        browser_proc: Optional[subprocess.Popen[bytes]] = None
        if not args.no_browser:
            browser_proc = launch_ui(url, active_mode)
            if browser_proc is not None:
                def watch_browser() -> None:
                    browser_proc.wait()
                    if not stop_event.is_set():
                        stop_event.set()
                        server.shutdown()

                threading.Thread(target=watch_browser, daemon=True).start()

        try:
            server.serve_forever(poll_interval=0.25)
        finally:
            if browser_proc is not None and browser_proc.poll() is None:
                browser_proc.terminate()
    return 0


if __name__ == "__main__":
    sys.exit(main())
