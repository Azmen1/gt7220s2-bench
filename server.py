#!/usr/bin/env python3
"""Zero-dependency HTTP dashboard server with real-time System Monitor history for GT7220S2."""

from __future__ import annotations

import argparse
import ipaddress
import json
import os
import re
import shutil
import socket
import subprocess
import threading
import time
from collections import deque
from datetime import datetime
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import parse_qs, urlparse

BASE_DIR = Path(__file__).resolve().parent
INDEX_HTML_PATH = BASE_DIR / "static" / "index.html"
DEFAULT_SERIAL = os.environ.get("GT7220S2_SERIAL", "F200000000000000")

_WEEKDAYS_PT = ["Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"]
_WPCTL_RE = re.compile(r"Volume:\s*([0-9.]+)(\s+\[MUTED\])?")
_BATT_LEVEL_RE = re.compile(r"level:\s*(\d+)")
_BATT_STATUS_RE = re.compile(r"status:\s*(\d+)")
_CPU_CORE_RE = re.compile(r"^cpu(\d+)$")
_DISK_DEV_RE = re.compile(r"^(nvme\d+n\d+|sd[a-z]+|vd[a-z]+|mmcblk\d+)$")

_CPU_LOCK = threading.Lock()
_PREV_CPU: tuple[int, int] | None = None

_TABLET_LOCK = threading.Lock()
_TABLET_CACHE: dict[str, Any] = {"ts": 0.0, "data": {"connected": False, "level": None, "charging": False}}

_GOOGLE_CLEAN_PKGS = [
    "com.google.android.apps.maps",
    "com.google.android.gm",
    "com.android.vending",
    "com.google.android.gsf",
    "com.google.android.talk",
    "com.google.android.voicesearch",
]


def _read_all_cpu_times() -> dict[str, tuple[int, int]]:
    """Return {label: (idle_time, total_time)} for total 'cpu' and each logical 'cpuN'."""
    result: dict[str, tuple[int, int]] = {}
    with open("/proc/stat", "r", encoding="utf-8") as fh:
        for line in fh:
            if not line.startswith("cpu"):
                break
            parts = line.split()
            if len(parts) < 5:
                continue
            label = parts[0]
            vals = [int(v) for v in parts[1:]]
            idle = vals[3] + (vals[4] if len(vals) > 4 else 0)
            result[label] = (idle, sum(vals))
    return result


def _read_cpu_times() -> tuple[int, int]:
    """Return (idle_time, total_time) summed across all CPUs from /proc/stat."""
    return _read_all_cpu_times().get("cpu", (0, 0))


def _read_net_totals() -> tuple[int, int]:
    """Return cumulative (rx_bytes, tx_bytes) across all non-loopback interfaces."""
    rx_total = 0
    tx_total = 0
    try:
        with open("/proc/net/dev", "r", encoding="utf-8") as fh:
            for line in fh:
                if ":" not in line:
                    continue
                iface, rest = line.split(":", 1)
                if iface.strip() == "lo":
                    continue
                fields = rest.split()
                if len(fields) >= 9:
                    rx_total += int(fields[0])
                    tx_total += int(fields[8])
    except (OSError, ValueError):
        pass
    return rx_total, tx_total


def _read_disk_io_totals() -> tuple[int, int]:
    """Return cumulative (read_bytes, write_bytes) across physical whole block devices."""
    read_sectors = 0
    write_sectors = 0
    try:
        with open("/proc/diskstats", "r", encoding="utf-8") as fh:
            for line in fh:
                fields = line.split()
                if len(fields) < 10:
                    continue
                dev_name = fields[2]
                if not _DISK_DEV_RE.match(dev_name):
                    continue
                read_sectors += int(fields[5])
                write_sectors += int(fields[9])
    except (OSError, ValueError):
        pass
    return read_sectors * 512, write_sectors * 512


def get_cpu_percent() -> float:
    """Compute system-wide CPU usage percentage using /proc/stat deltas."""
    global _PREV_CPU
    with _CPU_LOCK:
        if _PREV_CPU is None:
            _PREV_CPU = _read_cpu_times()
            time.sleep(0.1)
        cur = _read_cpu_times()
        prev_idle, prev_total = _PREV_CPU
        cur_idle, cur_total = cur
        _PREV_CPU = cur
        dt_total = cur_total - prev_total
        dt_idle = cur_idle - prev_idle
        if dt_total <= 0:
            return 0.0
        used = max(0.0, min(100.0, 100.0 * (dt_total - dt_idle) / float(dt_total)))
        return round(used, 1)


def get_cpu_temp_c() -> float | None:
    """Read host CPU temperature in Celsius from /sys/class/thermal."""
    thermal_root = Path("/sys/class/thermal")
    if not thermal_root.exists():
        return None
    readings: dict[str, float] = {}
    for zone in sorted(thermal_root.glob("thermal_zone*")):
        type_file = zone / "type"
        temp_file = zone / "temp"
        if not (type_file.exists() and temp_file.exists()):
            continue
        try:
            ztype = type_file.read_text(encoding="utf-8").strip()
            raw_temp = int(temp_file.read_text(encoding="utf-8").strip())
            if raw_temp > 0:
                readings[ztype] = round(raw_temp / 1000.0, 1)
        except (OSError, ValueError):
            continue

    for preferred in ("x86_pkg_temp", "TCPU", "coretemp", "k10temp"):
        if preferred in readings:
            return readings[preferred]
    for ztype, temp_c in readings.items():
        if "cpu" in ztype.lower() or "pkg" in ztype.lower():
            return temp_c
    return next(iter(readings.values()), None)


def get_ram_info() -> dict[str, Any]:
    """Read RAM, cache, and Swap usage from /proc/meminfo."""
    mem: dict[str, int] = {}
    with open("/proc/meminfo", "r", encoding="utf-8") as fh:
        for line in fh:
            if ":" not in line:
                continue
            key, rest = line.split(":", 1)
            tok = rest.strip().split()[0]
            try:
                mem[key] = int(tok)
            except ValueError:
                continue

    total_kb = mem.get("MemTotal", 0)
    avail_kb = mem.get("MemAvailable")
    if avail_kb is None:
        avail_kb = mem.get("MemFree", 0) + mem.get("Buffers", 0) + mem.get("Cached", 0)
    used_kb = max(0, total_kb - avail_kb)
    cache_kb = mem.get("Cached", 0) + mem.get("Buffers", 0)

    swap_total_kb = mem.get("SwapTotal", 0)
    swap_free_kb = mem.get("SwapFree", 0)
    swap_used_kb = max(0, swap_total_kb - swap_free_kb)

    gib = 1024.0 * 1024.0
    total_gb = round(total_kb / gib, 1)
    used_gb = round(used_kb / gib, 1)
    cache_gb = round(cache_kb / gib, 1)
    pct = round((used_kb * 100.0 / total_kb), 1) if total_kb > 0 else 0.0

    swap_total_gb = round(swap_total_kb / gib, 1)
    swap_used_gb = round(swap_used_kb / gib, 2)
    swap_pct = round((swap_used_kb * 100.0 / swap_total_kb), 1) if swap_total_kb > 0 else 0.0

    return {
        "used_gb": used_gb,
        "total_gb": total_gb,
        "percent": pct,
        "cache_gb": cache_gb,
        "swap_used_gb": swap_used_gb,
        "swap_total_gb": swap_total_gb,
        "swap_percent": swap_pct,
    }


def get_disk_info(path: str = "/") -> dict[str, Any]:
    """Return root filesystem disk usage in GB and percent."""
    usage = shutil.disk_usage(path)
    total_gb = round(usage.total / float(1024**3), 1)
    used_gb = round(usage.used / float(1024**3), 1)
    free_gb = round(usage.free / float(1024**3), 1)
    pct = round(usage.used * 100.0 / usage.total, 1) if usage.total > 0 else 0.0
    return {"used_gb": used_gb, "total_gb": total_gb, "free_gb": free_gb, "percent": pct}


def get_volume_info() -> dict[str, Any]:
    """Read default PipeWire audio sink volume and mute state via wpctl."""
    if not shutil.which("wpctl"):
        return {"percent": 0, "muted": False, "available": False}
    try:
        proc = subprocess.run(
            ["wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@"],
            capture_output=True,
            text=True,
            timeout=2.0,
            check=False,
        )
        m = _WPCTL_RE.search(proc.stdout)
        if proc.returncode == 0 and m:
            pct = int(round(float(m.group(1)) * 100.0))
            muted = bool(m.group(2))
            return {"percent": max(0, min(150, pct)), "muted": muted, "available": True}
    except (OSError, subprocess.SubprocessError, ValueError):
        pass
    return {"percent": 0, "muted": False, "available": False}


def get_host_ip() -> str:
    """Detect primary LAN IPv4 address without sending external traffic."""
    for target in (("192.168.2.1", 80), ("8.8.8.8", 80)):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            sock.connect(target)
            ip = sock.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
        except OSError:
            pass
        finally:
            sock.close()
    return "127.0.0.1"


def get_uptime_text() -> str:
    """Format host uptime from /proc/uptime."""
    try:
        secs = int(float(Path("/proc/uptime").read_text(encoding="utf-8").split()[0]))
        hours, rem = divmod(secs, 3600)
        mins = rem // 60
        return f"{hours}h {mins:02d}m"
    except (OSError, ValueError, IndexError):
        return "0h 00m"


def get_tablet_battery(serial: str = DEFAULT_SERIAL, force_refresh: bool = False) -> dict[str, Any]:
    """Query tablet battery via ADB with a 15-second cache and bounded timeout."""
    now = time.monotonic()
    with _TABLET_LOCK:
        if not force_refresh and (now - _TABLET_CACHE["ts"]) < 15.0:
            return dict(_TABLET_CACHE["data"])

        result: dict[str, Any] = {"connected": False, "level": None, "charging": False}
        if shutil.which("adb"):
            try:
                proc = subprocess.run(
                    ["adb", "-s", serial, "shell", "dumpsys", "battery"],
                    capture_output=True,
                    text=True,
                    timeout=2.0,
                    check=False,
                )
                if proc.returncode == 0 and "level:" in proc.stdout:
                    lvl_m = _BATT_LEVEL_RE.search(proc.stdout)
                    st_m = _BATT_STATUS_RE.search(proc.stdout)
                    level = int(lvl_m.group(1)) if lvl_m else None
                    charging = (st_m is not None and st_m.group(1) in ("2", "5")) or (
                        "USB powered: true" in proc.stdout or "AC powered: true" in proc.stdout
                    )
                    result = {"connected": True, "level": level, "charging": charging}
            except (OSError, subprocess.SubprocessError, ValueError):
                pass

        _TABLET_CACHE["ts"] = now
        _TABLET_CACHE["data"] = result
        return dict(result)


class MetricsHistory:
    """1-second background sampler maintaining a 60-sample ring buffer for live graphs."""

    def __init__(self, maxlen: int = 60) -> None:
        self._maxlen = maxlen
        self._lock = threading.Lock()
        self._started = False

        self.cpu: deque[float] = deque(maxlen=maxlen)
        self.cpu_cores: list[deque[float]] = []
        self.ram: deque[float] = deque(maxlen=maxlen)
        self.swap: deque[float] = deque(maxlen=maxlen)
        self.net_rx: deque[int] = deque(maxlen=maxlen)
        self.net_tx: deque[int] = deque(maxlen=maxlen)
        self.disk_r: deque[int] = deque(maxlen=maxlen)
        self.disk_w: deque[int] = deque(maxlen=maxlen)

        self._prev_cpu: dict[str, tuple[int, int]] | None = None
        self._prev_net: tuple[int, int] | None = None
        self._prev_disk: tuple[int, int] | None = None
        self._prev_ts: float | None = None

        self._latest_cpu: float = 0.0
        self._latest_cores: list[float] = []
        self._latest_net: dict[str, Any] = {"rx_bps": 0, "tx_bps": 0, "total_rx_gb": 0.0, "total_tx_gb": 0.0}
        self._latest_disk_io: dict[str, Any] = {"read_bps": 0, "write_bps": 0, "total_read_gb": 0.0, "total_write_gb": 0.0}

    @staticmethod
    def _sorted_core_labels(cpu_map: dict[str, tuple[int, int]]) -> list[str]:
        cores: list[tuple[int, str]] = []
        for label in cpu_map:
            m = _CPU_CORE_RE.match(label)
            if m:
                cores.append((int(m.group(1)), label))
        cores.sort(key=lambda item: item[0])
        return [item[1] for item in cores]

    @staticmethod
    def _cpu_delta_pct(prev: tuple[int, int], cur: tuple[int, int]) -> float:
        dt_total = cur[1] - prev[1]
        dt_idle = cur[0] - prev[0]
        if dt_total <= 0:
            return 0.0
        return round(max(0.0, min(100.0, 100.0 * (dt_total - dt_idle) / float(dt_total))), 1)

    def sample_once(self) -> None:
        """Capture one sample of CPU, per-core CPU, RAM/Swap, Net I/O, and Disk I/O."""
        need_seed = False
        with self._lock:
            need_seed = self._prev_ts is None

        if need_seed:
            with self._lock:
                if self._prev_ts is None:
                    self._prev_cpu = _read_all_cpu_times()
                    self._prev_net = _read_net_totals()
                    self._prev_disk = _read_disk_io_totals()
                    self._prev_ts = time.monotonic()
            time.sleep(0.08)

        now = time.monotonic()
        cur_cpu = _read_all_cpu_times()
        cur_net = _read_net_totals()
        cur_disk = _read_disk_io_totals()
        ram_info = get_ram_info()

        with self._lock:
            prev_cpu = self._prev_cpu or cur_cpu
            prev_net = self._prev_net or cur_net
            prev_disk = self._prev_disk or cur_disk
            dt = max(0.05, now - (self._prev_ts or now))

            total_pct = self._cpu_delta_pct(prev_cpu.get("cpu", (0, 0)), cur_cpu.get("cpu", (0, 0)))
            core_labels = self._sorted_core_labels(cur_cpu)
            if len(self.cpu_cores) != len(core_labels):
                self.cpu_cores = [deque(maxlen=self._maxlen) for _ in core_labels]

            cores_now: list[float] = []
            for idx, label in enumerate(core_labels):
                pct = self._cpu_delta_pct(prev_cpu.get(label, cur_cpu[label]), cur_cpu[label])
                cores_now.append(pct)
                self.cpu_cores[idx].append(pct)

            rx_bps = int(max(0, cur_net[0] - prev_net[0]) / dt)
            tx_bps = int(max(0, cur_net[1] - prev_net[1]) / dt)
            read_bps = int(max(0, cur_disk[0] - prev_disk[0]) / dt)
            write_bps = int(max(0, cur_disk[1] - prev_disk[1]) / dt)

            self.cpu.append(total_pct)
            self.ram.append(ram_info["percent"])
            self.swap.append(ram_info["swap_percent"])
            self.net_rx.append(rx_bps)
            self.net_tx.append(tx_bps)
            self.disk_r.append(read_bps)
            self.disk_w.append(write_bps)

            self._latest_cpu = total_pct
            self._latest_cores = cores_now
            gib = float(1024**3)
            self._latest_net = {
                "rx_bps": rx_bps,
                "tx_bps": tx_bps,
                "total_rx_gb": round(cur_net[0] / gib, 2),
                "total_tx_gb": round(cur_net[1] / gib, 2),
            }
            self._latest_disk_io = {
                "read_bps": read_bps,
                "write_bps": write_bps,
                "total_read_gb": round(cur_disk[0] / gib, 2),
                "total_write_gb": round(cur_disk[1] / gib, 2),
            }

            self._prev_cpu = cur_cpu
            self._prev_net = cur_net
            self._prev_disk = cur_disk
            self._prev_ts = now

    def start(self) -> None:
        """Start the background 1-second sampler thread (idempotent)."""
        with self._lock:
            if self._started:
                return
            self._started = True

        def _loop() -> None:
            while True:
                try:
                    self.sample_once()
                except Exception:
                    pass
                time.sleep(1.0)

        th = threading.Thread(target=_loop, name="metrics-sampler", daemon=True)
        th.start()

    def snapshot(self) -> dict[str, Any]:
        """Return latest point-in-time rates and full 60-sample history lists."""
        with self._lock:
            empty = len(self.cpu) == 0
        if empty:
            self.sample_once()
        with self._lock:
            return {
                "cpu_percent": self._latest_cpu,
                "cpu_cores": list(self._latest_cores),
                "net": dict(self._latest_net),
                "disk_io": dict(self._latest_disk_io),
                "history": {
                    "cpu": list(self.cpu),
                    "cpu_cores": [list(c) for c in self.cpu_cores],
                    "ram": list(self.ram),
                    "swap": list(self.swap),
                    "net_rx": list(self.net_rx),
                    "net_tx": list(self.net_tx),
                    "disk_r": list(self.disk_r),
                    "disk_w": list(self.disk_w),
                },
            }


_HISTORY = MetricsHistory(maxlen=60)


def collect_metrics() -> dict[str, Any]:
    """Collect all host + tablet metrics and 60s history returned by /api/metrics."""
    now = datetime.now()
    snap = _HISTORY.snapshot()
    return {
        "clock": now.strftime("%H:%M:%S"),
        "date": now.strftime("%d/%m/%Y"),
        "weekday": _WEEKDAYS_PT[now.weekday()],
        "cpu_percent": snap["cpu_percent"],
        "cpu_cores": snap["cpu_cores"],
        "cpu_temp_c": get_cpu_temp_c(),
        "ram": get_ram_info(),
        "disk": get_disk_info("/"),
        "net": snap["net"],
        "disk_io": snap["disk_io"],
        "volume": get_volume_info(),
        "host_ip": get_host_ip(),
        "uptime": get_uptime_text(),
        "tablet": get_tablet_battery(),
        "history": snap["history"],
    }


def _launch_detached(args: list[str]) -> bool:
    """Start a desktop GUI command detached without blocking the HTTP thread."""
    try:
        subprocess.Popen(
            args,
            stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            start_new_session=True,
            env=os.environ.copy(),
        )
        return True
    except OSError:
        return False


def execute_action(cmd: str) -> tuple[int, dict[str, Any]]:
    """Execute one strictly allowlisted local action."""
    if cmd == "vol_down":
        if not shutil.which("wpctl"):
            return HTTPStatus.SERVICE_UNAVAILABLE, {"ok": False, "error": "wpctl não encontrado"}
        subprocess.run(["wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", "5%-"], timeout=2.0, check=False)
        vol = get_volume_info()
        return HTTPStatus.OK, {"ok": True, "message": f"Volume: {vol['percent']}%", "volume": vol}

    if cmd == "vol_up":
        if not shutil.which("wpctl"):
            return HTTPStatus.SERVICE_UNAVAILABLE, {"ok": False, "error": "wpctl não encontrado"}
        subprocess.run(["wpctl", "set-volume", "-l", "1.0", "@DEFAULT_AUDIO_SINK@", "5%+"], timeout=2.0, check=False)
        vol = get_volume_info()
        return HTTPStatus.OK, {"ok": True, "message": f"Volume: {vol['percent']}%", "volume": vol}

    if cmd == "vol_mute":
        if not shutil.which("wpctl"):
            return HTTPStatus.SERVICE_UNAVAILABLE, {"ok": False, "error": "wpctl não encontrado"}
        subprocess.run(["wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", "toggle"], timeout=2.0, check=False)
        vol = get_volume_info()
        state = "Mudo ativado" if vol["muted"] else f"Som ativo ({vol['percent']}%)"
        return HTTPStatus.OK, {"ok": True, "message": state, "volume": vol}

    if cmd == "tablet_clean":
        if not shutil.which("adb"):
            return HTTPStatus.SERVICE_UNAVAILABLE, {"ok": False, "error": "adb não encontrado"}
        script = "; ".join(f"am force-stop {p}" for p in _GOOGLE_CLEAN_PKGS) + "; am kill-all"
        try:
            proc = subprocess.run(
                ["adb", "-s", DEFAULT_SERIAL, "shell", script],
                capture_output=True,
                text=True,
                timeout=15.0,
                check=False,
            )
            if proc.returncode == 0:
                get_tablet_battery(force_refresh=True)
                return HTTPStatus.OK, {"ok": True, "message": "RAM do tablet limpa!"}
            return HTTPStatus.BAD_GATEWAY, {"ok": False, "error": proc.stderr.strip() or "Falha no ADB"}
        except subprocess.TimeoutExpired:
            return HTTPStatus.GATEWAY_TIMEOUT, {"ok": False, "error": "Timeout ao limpar tablet via ADB"}

    if cmd == "open_terminal":
        for term in ("gnome-terminal", "x-terminal-emulator"):
            if shutil.which(term) and _launch_detached([term]):
                return HTTPStatus.OK, {"ok": True, "message": "Terminal aberto no PC"}
        return HTTPStatus.NOT_FOUND, {"ok": False, "error": "Nenhum terminal gráfico encontrado"}

    if cmd == "open_files":
        if shutil.which("xdg-open") and _launch_detached(["xdg-open", str(Path.home())]):
            return HTTPStatus.OK, {"ok": True, "message": "Gerenciador de arquivos aberto no PC"}
        return HTTPStatus.NOT_FOUND, {"ok": False, "error": "xdg-open não encontrado"}

    if cmd == "open_code":
        if shutil.which("code") and _launch_detached(["code"]):
            return HTTPStatus.OK, {"ok": True, "message": "VS Code aberto no PC"}
        return HTTPStatus.NOT_FOUND, {"ok": False, "error": "VS Code (code) não encontrado no PATH"}

    return HTTPStatus.BAD_REQUEST, {"ok": False, "error": "Unknown action"}


def _is_allowed_client(client_ip: str) -> bool:
    """Allow only private LAN and loopback clients."""
    try:
        addr = ipaddress.ip_address(client_ip.split("%", 1)[0])
        if getattr(addr, "ipv4_mapped", None):
            addr = addr.ipv4_mapped
        return bool(addr.is_private or addr.is_loopback)
    except ValueError:
        return False


class BenchRequestHandler(BaseHTTPRequestHandler):
    """HTTP request handler serving static UI, live metrics, and allowlisted actions."""

    server_version = "GT7220S2Bench/1.1"

    def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
        return

    def _send_json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _check_client(self) -> bool:
        client_ip = self.client_address[0]
        if not _is_allowed_client(client_ip):
            self._send_json(HTTPStatus.FORBIDDEN, {"ok": False, "error": "Forbidden"})
            return False
        return True

    def do_GET(self) -> None:  # noqa: N802
        if not self._check_client():
            return
        parsed = urlparse(self.path)
        if parsed.path in ("/", "/index.html"):
            try:
                html = INDEX_HTML_PATH.read_bytes()
            except OSError:
                self._send_json(HTTPStatus.NOT_FOUND, {"ok": False, "error": "index.html not found"})
                return
            self.send_response(HTTPStatus.OK)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(html)))
            self.end_headers()
            self.wfile.write(html)
            return

        if parsed.path == "/api/health":
            self._send_json(HTTPStatus.OK, {"ok": True})
            return

        if parsed.path == "/api/metrics":
            self._send_json(HTTPStatus.OK, collect_metrics())
            return

        self._send_json(HTTPStatus.NOT_FOUND, {"ok": False, "error": "Not found"})

    def do_POST(self) -> None:  # noqa: N802
        if not self._check_client():
            return
        parsed = urlparse(self.path)
        if parsed.path != "/api/action":
            self._send_json(HTTPStatus.NOT_FOUND, {"ok": False, "error": "Not found"})
            return

        content_len = int(self.headers.get("Content-Length") or "0")
        raw_body = self.rfile.read(min(content_len, 4096)) if content_len > 0 else b""

        qs = parse_qs(parsed.query)
        cmd = (qs.get("cmd") or [""])[0].strip()
        if not cmd and raw_body:
            try:
                body_obj = json.loads(raw_body.decode("utf-8"))
                if isinstance(body_obj, dict):
                    cmd = str(body_obj.get("cmd") or "").strip()
            except (UnicodeDecodeError, json.JSONDecodeError):
                pass

        status, payload = execute_action(cmd)
        self._send_json(status, payload)


class ReusableThreadingHTTPServer(ThreadingHTTPServer):
    allow_reuse_address = True
    daemon_threads = True


def create_server(host: str = "0.0.0.0", port: int = 8765) -> ReusableThreadingHTTPServer:
    """Create the bench HTTP server instance and start the 1s history sampler."""
    _HISTORY.start()
    return ReusableThreadingHTTPServer((host, port), BenchRequestHandler)


def main() -> None:
    parser = argparse.ArgumentParser(description="GT7220S2 PC Bench Dashboard Server")
    parser.add_argument("--host", default="0.0.0.0", help="Bind address (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=8765, help="Port to listen on (default: 8765)")
    args = parser.parse_args()

    srv = create_server(args.host, args.port)
    lan_ip = get_host_ip()
    print(f"GT7220S2 Bench Server listening on http://{lan_ip}:{srv.server_address[1]}/", flush=True)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        srv.server_close()


if __name__ == "__main__":
    main()
