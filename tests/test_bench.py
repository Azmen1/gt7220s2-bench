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
        self.assertEqual(send_to_tablet.resolve_remote_dir("livro.epub", "internal"), "/mnt/sdcard/documents")
        self.assertEqual(send_to_tablet.resolve_remote_dir("livro.epub", "sd"), "/mnt/ext_sd/PDFs")
        self.assertEqual(send_to_tablet.resolve_remote_dir("livro.epub", "internal", genre="Filosofia"), "/mnt/sdcard/documents/Filosofia")
        self.assertEqual(send_to_tablet.resolve_remote_dir("manual.pdf", "sd", genre="Técnico/Redes"), "/mnt/ext_sd/PDFs/Técnico-Redes")
        self.assertEqual(send_to_tablet.resolve_remote_dir("vol01.cbz", "internal"), "/mnt/sdcard/documents/Mangá")
        self.assertEqual(send_to_tablet.resolve_remote_dir("vol01.cbr", "sd"), "/mnt/ext_sd/PDFs/Mangá")
        self.assertEqual(send_to_tablet.resolve_remote_dir("hq.cbz", "internal", genre="Comics"), "/mnt/sdcard/documents/Comics")
        self.assertEqual(send_to_tablet.resolve_remote_dir("aula.mp4", "internal", genre="Filosofia"), "/mnt/sdcard/Movies")
        with self.assertRaises(ValueError):
            send_to_tablet.resolve_remote_dir("livro.epub", "internal", genre="../etc")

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

    def test_epub_book_java_parser(self) -> None:
        import subprocess
        import tempfile
        import zipfile

        epub_java = APP_DIR / "android-launcher" / "src" / "com" / "pitter" / "benchlauncher" / "EpubBook.java"
        self.assertTrue(epub_java.is_file())

        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp)
            epub2 = t / "book2.epub"
            with zipfile.ZipFile(epub2, "w") as zf:
                zf.writestr("mimetype", "application/epub+zip")
                zf.writestr(
                    "META-INF/container.xml",
                    '<?xml version="1.0" encoding="UTF-8"?>'
                    '<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
                    '<rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>'
                    "</container>",
                )
                zf.writestr(
                    "OEBPS/content.opf",
                    '<?xml version="1.0" encoding="UTF-8"?>'
                    '<package xmlns="http://www.idpf.org/2007/opf" version="2.0">'
                    '<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
                    "<dc:title>Dom Casmurro</dc:title>"
                    "<dc:creator>Machado de Assis</dc:creator>"
                    "</metadata>"
                    "<manifest>"
                    '<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>'
                    '<item id="cover" href="Text/cover.xhtml" media-type="application/xhtml+xml"/>'
                    '<item id="ch1" href="Text/cap%201.xhtml" media-type="application/xhtml+xml"/>'
                    '<item id="img1" href="Images/capa.jpg" media-type="image/jpeg"/>'
                    "</manifest>"
                    '<spine toc="ncx"><itemref idref="cover"/><itemref idref="ch1"/></spine>'
                    "</package>",
                )
                zf.writestr(
                    "OEBPS/toc.ncx",
                    '<?xml version="1.0" encoding="UTF-8"?>'
                    '<!DOCTYPE ncx PUBLIC "-//NISO//DTD ncx 2005-1//EN" "http://www.daisy.org/z3986/2005/ncx-2005-1.dtd">'
                    '<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">'
                    "<navMap>"
                    '<navPoint id="p1"><navLabel><text>Capa</text></navLabel><content src="Text/cover.xhtml"/></navPoint>'
                    '<navPoint id="p2"><navLabel><text>Do Título</text></navLabel><content src="Text/cap%201.xhtml#start"/></navPoint>'
                    "</navMap></ncx>",
                )
                zf.writestr(
                    "OEBPS/Text/cover.xhtml",
                    '<?xml version="1.0" encoding="utf-8"?>'
                    '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">'
                    '<html xmlns="http://www.w3.org/1999/xhtml"><head><title>SEGREDO_TITLE</title>'
                    "<style>body { color: red; SEGREDO_STYLE }</style></head>"
                    '<body><svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink">'
                    '<image width="600" height="800" xlink:href="../Images/capa.jpg"/>'
                    "</svg></body></html>",
                )
                zf.writestr(
                    "OEBPS/Text/cap 1.xhtml",
                    "<html><head><title>Cap 1</title></head><body><h1>Capítulo Um</h1><p>Uma noite destas...</p></body></html>",
                )
                zf.writestr("OEBPS/Images/capa.jpg", b"\xff\xd8\xff\xe0img")

            epub3 = t / "book3.epub"
            with zipfile.ZipFile(epub3, "w") as zf:
                zf.writestr("mimetype", "application/epub+zip")
                zf.writestr(
                    "META-INF/container.xml",
                    '<container version="1.0"><rootfiles><rootfile full-path="EPUB/package.opf"/></rootfiles></container>',
                )
                zf.writestr(
                    "EPUB/package.opf",
                    '<?xml version="1.0" encoding="UTF-8"?>'
                    '<package xmlns="http://www.idpf.org/2007/opf" version="3.0">'
                    '<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
                    "<dc:title>Memórias Póstumas</dc:title>"
                    "<dc:creator>Machado</dc:creator>"
                    "</metadata>"
                    "<manifest>"
                    '<item id="nav" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>'
                    '<item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>'
                    "</manifest>"
                    '<spine><itemref idref="c1"/></spine>'
                    "</package>",
                )
                zf.writestr(
                    "EPUB/nav.xhtml",
                    '<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">'
                    '<body><nav epub:type="toc"><ol><li><a href="ch1.xhtml">Óbito do Autor</a></li></ol></nav></body></html>',
                )
                zf.writestr(
                    "EPUB/ch1.xhtml",
                    "<html><body><p>Atenção: acentuação e &apos;aspas&apos;.</p><ul><li>Item 1</li></ul></body></html>",
                )

            runner = t / "EpubTestRunner.java"
            runner.write_text(
                "import com.pitter.benchlauncher.EpubBook;\n"
                "import java.io.File;\n"
                "public class EpubTestRunner {\n"
                "  static void eq(String msg, Object expected, Object actual) {\n"
                "    if (!expected.equals(actual)) throw new AssertionError(msg + \": expected=\" + expected + \" actual=\" + actual);\n"
                "  }\n"
                "  static void ok(String msg, boolean cond) {\n"
                "    if (!cond) throw new AssertionError(msg);\n"
                "  }\n"
                "  public static void main(String[] args) throws Exception {\n"
                "    EpubBook b2 = EpubBook.open(new File(args[0]));\n"
                "    try {\n"
                "      eq(\"b2.title\", \"Dom Casmurro\", b2.title);\n"
                "      eq(\"b2.author\", \"Machado de Assis\", b2.author);\n"
                "      ok(\"b2.hasDrm\", !b2.hasDrm);\n"
                "      eq(\"b2.chapters.size\", 2, b2.chapters.size());\n"
                "      eq(\"b2.ch0.title\", \"Capa\", b2.chapters.get(0).title);\n"
                "      eq(\"b2.ch1.title\", \"Do Título\", b2.chapters.get(1).title);\n"
                "      eq(\"b2.ch1.path\", \"OEBPS/Text/cap 1.xhtml\", b2.chapters.get(1).entryPath);\n"
                "      String h0 = b2.readChapterHtml(0);\n"
                "      ok(\"strip title\", !h0.contains(\"SEGREDO_TITLE\"));\n"
                "      ok(\"strip style\", !h0.contains(\"SEGREDO_STYLE\"));\n"
                "      ok(\"svg to img\", h0.contains(\"<img src=\\\"../Images/capa.jpg\\\"/>\"));\n"
                "      eq(\"resolve\", \"OEBPS/Images/capa.jpg\", EpubBook.resolvePath(EpubBook.parentDir(b2.chapters.get(0).entryPath), \"../Images/capa.jpg\"));\n"
                "      eq(\"resolve_plus\", \"OEBPS/a+b c.xhtml\", EpubBook.resolvePath(\"OEBPS/\", \"a+b%20c.xhtml#frag\"));\n"
                "      ok(\"img bytes\", b2.readEntryBytes(\"OEBPS/Images/capa.jpg\", 1024).length > 0);\n"
                "    } finally { b2.close(); }\n"
                "    EpubBook b3 = EpubBook.open(new File(args[1]));\n"
                "    try {\n"
                "      eq(\"b3.title\", \"Memórias Póstumas\", b3.title);\n"
                "      eq(\"b3.chapters.size\", 1, b3.chapters.size());\n"
                "      eq(\"b3.ch0.title\", \"Óbito do Autor\", b3.chapters.get(0).title);\n"
                "      String h3 = b3.readChapterHtml(0);\n"
                "      ok(\"utf8\", h3.contains(\"acentuação\"));\n"
                "      ok(\"apos\", h3.contains(\"&#39;aspas&#39;\"));\n"
                "      ok(\"li\", h3.contains(\"&#8226; Item 1\"));\n"
                "    } finally { b3.close(); }\n"
                "    System.out.println(\"EPUB_TEST_OK\");\n"
                "  }\n"
                "}\n",
                encoding="utf-8",
            )

            out_dir = t / "classes"
            out_dir.mkdir()
            comp = subprocess.run(
                ["javac", "-encoding", "UTF-8", "-d", str(out_dir), str(epub_java), str(runner)],
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(comp.returncode, 0, msg=f"javac failed:\n{comp.stderr}")

            run = subprocess.run(
                ["java", "-cp", str(out_dir), "EpubTestRunner", str(epub2), str(epub3)],
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(run.returncode, 0, msg=f"java failed:\n{run.stdout}\n{run.stderr}")
            self.assertIn("EPUB_TEST_OK", run.stdout)

    def test_comic_book_java_parser(self) -> None:
        import subprocess
        import tempfile
        import zipfile

        comic_java = APP_DIR / "android-launcher" / "src" / "com" / "pitter" / "benchlauncher" / "ComicBook.java"
        self.assertTrue(comic_java.is_file())

        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp)
            cbz = t / "manga_vol1.cbz"
            with zipfile.ZipFile(cbz, "w") as zf:
                zf.writestr("ch1/page10.jpg", b"p10")
                zf.writestr("ch1/page2.jpg", b"p2")
                zf.writestr("ch1/page1.jpg", b"p1")
                zf.writestr("__MACOSX/._page1.jpg", b"junk")
                zf.writestr("ch1/.DS_Store", b"junk")
                zf.writestr("ch1/notes.txt", b"ignored")

            runner = t / "ComicTestRunner.java"
            runner.write_text(
                "import com.pitter.benchlauncher.ComicBook;\n"
                "import java.io.File;\n"
                "public class ComicTestRunner {\n"
                "  static void eq(String msg, Object expected, Object actual) {\n"
                "    if (!expected.equals(actual)) throw new AssertionError(msg + \": expected=\" + expected + \" actual=\" + actual);\n"
                "  }\n"
                "  public static void main(String[] args) throws Exception {\n"
                "    ComicBook cb = ComicBook.open(new File(args[0]));\n"
                "    try {\n"
                "      eq(\"count\", 3, cb.getPageCount());\n"
                "      eq(\"p0\", \"ch1/page1.jpg\", cb.pageEntries.get(0));\n"
                "      eq(\"p1\", \"ch1/page2.jpg\", cb.pageEntries.get(1));\n"
                "      eq(\"p2\", \"ch1/page10.jpg\", cb.pageEntries.get(2));\n"
                "      eq(\"bytes\", \"p2\", new String(cb.readPageBytes(1, 1024), \"UTF-8\"));\n"
                "    } finally { cb.close(); }\n"
                "    System.out.println(\"CBZ_TEST_OK\");\n"
                "  }\n"
                "}\n",
                encoding="utf-8",
            )

            out_dir = t / "classes"
            out_dir.mkdir()
            comp = subprocess.run(
                ["javac", "-encoding", "UTF-8", "-d", str(out_dir), str(comic_java), str(runner)],
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(comp.returncode, 0, msg=f"javac failed:\n{comp.stderr}")

            run = subprocess.run(
                ["java", "-cp", str(out_dir), "ComicTestRunner", str(cbz)],
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(run.returncode, 0, msg=f"java failed:\n{run.stdout}\n{run.stderr}")
            self.assertIn("CBZ_TEST_OK", run.stdout)

    def test_convert_comic_to_cbz_optimization(self) -> None:
        import tempfile
        import zipfile
        from io import BytesIO
        from PIL import Image, features

        with tempfile.TemporaryDirectory() as tmp:
            t = Path(tmp)
            src_cbz = t / "scan_bruto.cbz"
            has_webp = bool(features.check("webp"))
            with zipfile.ZipFile(src_cbz, "w") as zf:
                big_png = BytesIO()
                Image.new("RGBA", (1800, 2400), (200, 210, 220, 255)).save(big_png, format="PNG")
                zf.writestr("page10.png", big_png.getvalue())

                small_fmt = "WEBP" if has_webp else "PNG"
                small_ext = ".webp" if has_webp else ".png"
                small_buf = BytesIO()
                Image.new("RGB", (600, 900), (240, 240, 240)).save(small_buf, format=small_fmt)
                zf.writestr(f"page2{small_ext}", small_buf.getvalue())

            out_cbz = send_to_tablet.convert_comic_to_cbz(src_cbz, t / "out", optimize=True, max_dim=1200)
            self.assertEqual(out_cbz.name, "scan_bruto.cbz")
            with zipfile.ZipFile(out_cbz, "r") as zf:
                names = zf.namelist()
                self.assertEqual(names, ["page2.jpg", "page10.jpg"])
                with Image.open(BytesIO(zf.read("page10.jpg"))) as im:
                    self.assertLessEqual(max(im.size), 1200)
                    self.assertEqual(im.mode, "RGB")

            img_dir = t / "cap_pasta"
            img_dir.mkdir()
            Image.new("RGB", (400, 600), (255, 255, 255)).save(img_dir / "10.jpg", format="JPEG")
            Image.new("RGB", (400, 600), (255, 255, 255)).save(img_dir / "2.jpg", format="JPEG")
            packed = send_to_tablet.convert_comic_to_cbz(img_dir, t / "out2", optimize=False, max_dim=1200)
            with zipfile.ZipFile(packed, "r") as zf:
                self.assertEqual(zf.namelist(), ["2.jpg", "10.jpg"])


if __name__ == "__main__":
    unittest.main()
