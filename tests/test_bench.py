"""Unit and live HTTP integration tests for gt7220s2-bench."""

from __future__ import annotations

import json
import re
import sys
import threading
import unittest
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

APP_DIR = Path(__file__).resolve().parents[1]
if str(APP_DIR) not in sys.path:
    sys.path.insert(0, str(APP_DIR))

import send_to_tablet  # noqa: E402
import server  # noqa: E402


class Gt7220s2BenchTests(unittest.TestCase):
    def test_index_html_is_strict_es5_and_classic_css(self) -> None:
        html = (APP_DIR / "static" / "index.html").read_text(encoding="utf-8")
        self.assertIn("<canvas", html)
        style_match = re.search(r"<style[^>]*>(.*?)</style>", html, re.DOTALL | re.IGNORECASE)
        script_match = re.search(r"<script[^>]*>(.*?)</script>", html, re.DOTALL | re.IGNORECASE)
        self.assertIsNotNone(style_match)
        self.assertIsNotNone(script_match)

        css = style_match.group(1)
        js = script_match.group(1)

        for forbidden_css in (r"display:\s*flex", r"display:\s*grid", r"var\(--", r"calc\("):
            self.assertIsNone(re.search(forbidden_css, css, re.IGNORECASE), f"Modern CSS found: {forbidden_css}")

        for forbidden_js in (r"\blet\b", r"\bconst\b", r"=>", r"\bfetch\s*\(", r"`"):
            self.assertIsNone(re.search(forbidden_js, js), f"ES6+ syntax found: {forbidden_js}")

    def test_collect_metrics_shape(self) -> None:
        data = server.collect_metrics()
        for key in (
            "clock",
            "date",
            "weekday",
            "cpu_percent",
            "cpu_cores",
            "cpu_temp_c",
            "ram",
            "disk",
            "net",
            "disk_io",
            "volume",
            "host_ip",
            "uptime",
            "tablet",
            "history",
        ):
            self.assertIn(key, data)
        self.assertGreaterEqual(data["cpu_percent"], 0.0)
        self.assertLessEqual(data["cpu_percent"], 100.0)
        self.assertIsInstance(data["cpu_cores"], list)
        self.assertGreater(len(data["cpu_cores"]), 0)

        self.assertGreater(data["ram"]["total_gb"], 0.0)
        self.assertIn("cache_gb", data["ram"])
        self.assertIn("swap_percent", data["ram"])
        self.assertGreater(data["disk"]["total_gb"], 0.0)

        for net_key in ("rx_bps", "tx_bps", "total_rx_gb", "total_tx_gb"):
            self.assertIn(net_key, data["net"])
        for io_key in ("read_bps", "write_bps", "total_read_gb", "total_write_gb"):
            self.assertIn(io_key, data["disk_io"])

        hist = data["history"]
        for hist_key in ("cpu", "cpu_cores", "ram", "swap", "net_rx", "net_tx", "disk_r", "disk_w"):
            self.assertIn(hist_key, hist)
            self.assertGreater(len(hist[hist_key]), 0)

    def test_http_server_endpoints_and_allowlist(self) -> None:
        self.assertTrue(server._is_allowed_client("127.0.0.1"))
        self.assertTrue(server._is_allowed_client("192.168.2.110"))
        self.assertTrue(server._is_allowed_client("::ffff:192.168.2.110"))
        self.assertFalse(server._is_allowed_client("8.8.8.8"))

        srv = server.create_server("127.0.0.1", 0)
        port = srv.server_address[1]
        th = threading.Thread(target=srv.serve_forever, daemon=True)
        th.start()
        try:
            with urlopen(f"http://127.0.0.1:{port}/api/health", timeout=5) as resp:
                self.assertEqual(resp.status, 200)
                self.assertEqual(json.loads(resp.read().decode("utf-8")), {"ok": True})

            with urlopen(f"http://127.0.0.1:{port}/", timeout=5) as resp:
                self.assertEqual(resp.status, 200)
                body = resp.read().decode("utf-8")
                self.assertIn("BANCADA LINUX", body)
                self.assertIn("c-g-cpu", body)

            with urlopen(f"http://127.0.0.1:{port}/api/metrics", timeout=5) as resp:
                self.assertEqual(resp.status, 200)
                metrics = json.loads(resp.read().decode("utf-8"))
                self.assertIn("cpu_percent", metrics)
                self.assertIn("history", metrics)

            req = Request(f"http://127.0.0.1:{port}/api/action?cmd=rm_rf_invalid", data=b"", method="POST")
            with self.assertRaises(HTTPError) as ctx:
                urlopen(req, timeout=5)
            self.assertEqual(ctx.exception.code, 400)
            err_payload = json.loads(ctx.exception.read().decode("utf-8"))
            self.assertFalse(err_payload["ok"])
        finally:
            srv.shutdown()
            srv.server_close()
            th.join(timeout=2)

    def test_send_to_tablet_routing(self) -> None:
        self.assertEqual(send_to_tablet.resolve_remote_dir("manual.pdf", "internal"), "/mnt/sdcard/documents")
        self.assertEqual(send_to_tablet.resolve_remote_dir("aula.MP4", "internal"), "/mnt/sdcard/Movies")
        self.assertEqual(send_to_tablet.resolve_remote_dir("audio.mp3", "internal"), "/mnt/sdcard/Music")
        self.assertEqual(send_to_tablet.resolve_remote_dir("foto.jpg", "internal"), "/mnt/sdcard/Pictures")
        self.assertEqual(send_to_tablet.resolve_remote_dir("pacote.zip", "internal"), "/mnt/sdcard/Download")

        self.assertEqual(send_to_tablet.resolve_remote_dir("manual.pdf", "sd"), "/mnt/ext_sd/PDFs")
        self.assertEqual(send_to_tablet.resolve_remote_dir("filme.mkv", "sd"), "/mnt/ext_sd/Videos")
        self.assertEqual(send_to_tablet.resolve_remote_dir("som.ogg", "sd"), "/mnt/ext_sd/Music")
        self.assertEqual(send_to_tablet.resolve_remote_dir("img.png", "sd"), "/mnt/ext_sd/Pictures")
        self.assertEqual(send_to_tablet.resolve_remote_dir("outro.zip", "sd"), "/mnt/ext_sd/Download")
        self.assertEqual(send_to_tablet.resolve_remote_dir("apostila.bbook", "internal"), "/mnt/sdcard/documents")
        self.assertEqual(send_to_tablet.resolve_remote_dir("apostila.bbook", "sd"), "/mnt/ext_sd/PDFs")

    def test_find_companion_media(self) -> None:
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            d = Path(tmp)
            video = d / "aula01.mp4"
            video.write_bytes(b"mp4")
            (d / "aula01.srt").write_text("1\n00:00:01,000 --> 00:00:02,000\nOi\n", encoding="utf-8")
            (d / "aula01.pt.srt").write_text("", encoding="utf-8")
            (d / "aula01.audio.en.m4a").write_bytes(b"m4a")
            (d / "outro.srt").write_text("", encoding="utf-8")
            found = send_to_tablet.find_companion_media(video)
            names = [p.name for p in found]
            self.assertEqual(names, ["aula01.audio.en.m4a", "aula01.pt.srt", "aula01.srt"])

    def test_convert_pdf_to_bbook_with_pdftoppm(self) -> None:
        import tempfile
        from unittest import mock

        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp)
            fake_pdf = t / "manual_teste.pdf"
            fake_pdf.write_bytes(b"%PDF-1.4\n")

            def fake_run(cmd, **kwargs):
                prefix = Path(cmd[-1])
                (prefix.parent / "page-1.jpg").write_bytes(b"\xff\xd8\xff\xe0")
                (prefix.parent / "page-2.jpg").write_bytes(b"\xff\xd8\xff\xe0")
                return mock.Mock(returncode=0, stdout="", stderr="")

            with mock.patch("send_to_tablet._find_pdftoppm", return_value="/usr/bin/pdftoppm"), \
                 mock.patch("subprocess.run", side_effect=fake_run):
                book = send_to_tablet.convert_pdf_to_bbook(fake_pdf, t / "out", dpi=130)
                self.assertTrue(book.is_dir())
                self.assertEqual(book.name, "manual_teste.bbook")
                self.assertTrue((book / "book.json").is_file())
                self.assertTrue((book / "page-1.jpg").is_file())
                self.assertTrue((book / "page-2.jpg").is_file())
                meta = json.loads((book / "book.json").read_text(encoding="utf-8"))
                self.assertEqual(meta["pages"], 2)


if __name__ == "__main__":
    unittest.main()
