#!/usr/bin/env python3
"""Push PDFs (.bbook), videos (+ .srt/.audio companions), music, and images to GT7220S2 via ADB."""

from __future__ import annotations

import argparse
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import tempfile
import zipfile
from io import BytesIO
from pathlib import Path

DEFAULT_SERIAL = os.environ.get("GT7220S2_SERIAL", "F200000000000000")

PDF_EXTS = {".pdf", ".epub", ".txt", ".md", ".html", ".htm", ".doc", ".docx", ".bbook"}
MANGA_EXTS = {".cbz", ".cbr"}
VIDEO_EXTS = {".mp4", ".mkv", ".avi", ".webm", ".mov", ".m4v", ".3gp"}
AUDIO_EXTS = {".mp3", ".ogg", ".wav", ".flac", ".m4a", ".aac"}
IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".bmp"}
COMIC_IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}


def sanitize_genre(genre: str | None) -> str:
    """Validate and normalize a book genre subfolder name."""
    if genre is None:
        return ""
    raw = genre.strip()
    if not raw:
        return ""
    if ".." in raw:
        raise ValueError(f"Gênero inválido: {genre}")
    cleaned = raw.replace("/", "-").replace("\\", "-").strip(". ")
    if not cleaned or cleaned in (".", ".."):
        raise ValueError(f"Gênero inválido: {genre}")
    return cleaned


def resolve_remote_dir(filename: str, dest: str = "internal", genre: str | None = None) -> str:
    """Resolve target folder on the tablet based on file extension, destination, and optional genre."""
    ext = Path(filename).suffix.lower()
    if dest not in ("internal", "sd"):
        raise ValueError(f"Unsupported dest: {dest}")

    clean_genre = sanitize_genre(genre)
    if dest == "internal":
        if ext in MANGA_EXTS:
            target_genre = clean_genre or "Mangá"
            return f"/mnt/sdcard/documents/{target_genre}"
        if ext in PDF_EXTS or ext in {".bbook"}:
            base = "/mnt/sdcard/documents"
            return f"{base}/{clean_genre}" if clean_genre else base
        if ext in VIDEO_EXTS or ext == ".srt":
            return "/mnt/sdcard/Movies"
        if ext in AUDIO_EXTS:
            return "/mnt/sdcard/Music"
        if ext in IMAGE_EXTS:
            return "/mnt/sdcard/Pictures"
        return "/mnt/sdcard/Download"

    if ext in MANGA_EXTS:
        target_genre = clean_genre or "Mangá"
        return f"/mnt/ext_sd/PDFs/{target_genre}"
    if ext in PDF_EXTS or ext in {".bbook"}:
        base = "/mnt/ext_sd/PDFs"
        return f"{base}/{clean_genre}" if clean_genre else base
    if ext in VIDEO_EXTS or ext == ".srt":
        return "/mnt/ext_sd/Videos"
    if ext in AUDIO_EXTS:
        return "/mnt/ext_sd/Music"
    if ext in IMAGE_EXTS:
        return "/mnt/ext_sd/Pictures"
    return "/mnt/ext_sd/Download"


def _adb(serial: str, *args: str, timeout: float = 60.0) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        ["adb", "-s", serial, *args],
        capture_output=True,
        text=True,
        timeout=timeout,
        check=False,
    )


def _find_pdftoppm() -> str | None:
    found = shutil.which("pdftoppm")
    if found:
        return found
    home_bin = Path.home() / "bin" / "pdftoppm"
    if home_bin.is_file():
        return str(home_bin)
    return None


def list_tablet_media(serial: str) -> int:
    """List PDFs, books, videos, and images currently on internal and SD folders."""
    folders = [
        "/mnt/sdcard/documents",
        "/mnt/sdcard/Books",
        "/mnt/sdcard/Movies",
        "/mnt/sdcard/Pictures",
        "/mnt/ext_sd/PDFs",
        "/mnt/ext_sd/Books",
        "/mnt/ext_sd/Videos",
    ]
    for folder in folders:
        print(f"=== {folder} ===")
        proc = _adb(serial, "shell", f"ls -la {shlex.quote(folder)} 2>&1", timeout=10.0)
        out = proc.stdout.strip()
        print(out if out else "(vazio)")
    return 0


def convert_pdf_to_bbook(src: Path, tmp_dir: Path, dpi: int = 130) -> Path:
    """Render a PDF into an instant-opening .bbook image folder using pdftoppm."""
    pdftoppm = _find_pdftoppm()
    if not pdftoppm:
        raise RuntimeError("pdftoppm não encontrado (necessário para converter PDF para leitor nativo).")

    book_dir = tmp_dir / f"{src.stem}.bbook"
    book_dir.mkdir(parents=True, exist_ok=True)
    prefix = book_dir / "page"

    cmd = [
        pdftoppm,
        "-jpeg",
        "-jpegopt",
        "quality=88",
        "-r",
        str(dpi),
        str(src),
        str(prefix),
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True, check=False)
    pages = sorted(book_dir.glob("page*.jpg"))
    if proc.returncode != 0 or not pages:
        err = proc.stderr.strip() or proc.stdout.strip() or "nenhuma página gerada"
        raise RuntimeError(f"Falha ao converter PDF {src.name}: {err}")

    meta = {"title": src.stem, "pages": len(pages), "dpi": dpi}
    (book_dir / "book.json").write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8")
    return book_dir


def _natural_sort_key(text: str) -> list[int | str]:
    """Split text into lowercase strings and ints for natural page sorting."""
    parts = re.split(r"(\d+)", text.lower())
    return [int(p) if p.isdigit() else p for p in parts]


def _is_comic_image_name(name: str) -> bool:
    norm = name.replace("\\", "/")
    if "__MACOSX/" in norm:
        return False
    base = norm.rsplit("/", 1)[-1]
    if base.startswith("."):
        return False
    return Path(base).suffix.lower() in COMIC_IMAGE_EXTS


def _optimize_image_bytes(raw: bytes, ext: str, optimize: bool, max_dim: int) -> tuple[bytes, str]:
    """Convert WebP (or any image when optimize=True) to <=max_dim RGB JPEG for Android 4.0.4."""
    need_convert = optimize or ext == ".webp"
    if not need_convert:
        return raw, ext
    try:
        from PIL import Image
    except ImportError as exc:
        raise RuntimeError("Pillow não encontrado para otimizar imagens de mangá.") from exc

    with Image.open(BytesIO(raw)) as img:
        if img.mode in ("RGBA", "LA", "P"):
            bg = Image.new("RGB", img.size, (255, 255, 255))
            rgba = img.convert("RGBA")
            bg.paste(rgba, mask=rgba.split()[3])
            img_rgb = bg
        else:
            img_rgb = img.convert("RGB")
        if optimize and (img_rgb.width > max_dim or img_rgb.height > max_dim):
            resampling = getattr(Image, "Resampling", Image).LANCZOS
            img_rgb.thumbnail((max_dim, max_dim), resampling)
        buf = BytesIO()
        img_rgb.save(buf, format="JPEG", quality=84, optimize=True)
        return buf.getvalue(), ".jpg"


def _extract_cbr_to_dir(src: Path, extract_dir: Path) -> None:
    """Extract a RAR (.cbr) archive using the first available system extractor."""
    if shutil.which("unar"):
        cmd = ["unar", "-q", "-o", str(extract_dir), str(src)]
    elif shutil.which("7z"):
        cmd = ["7z", "x", "-y", f"-o{extract_dir}", str(src)]
    elif shutil.which("unrar"):
        cmd = ["unrar", "x", "-y", str(src), f"{extract_dir}/"]
    elif shutil.which("bsdtar"):
        cmd = ["bsdtar", "-xf", str(src), "-C", str(extract_dir)]
    else:
        raise RuntimeError("Para converter .cbr, instale: sudo apt install unar (ou p7zip-full)")

    proc = subprocess.run(cmd, capture_output=True, text=True, check=False)
    if proc.returncode != 0:
        err = proc.stderr.strip() or proc.stdout.strip() or "falha ao extrair .cbr"
        raise RuntimeError(f"Erro ao extrair {src.name}: {err}")


def convert_comic_to_cbz(src: Path, tmp_dir: Path, optimize: bool = False, max_dim: int = 1200) -> Path:
    """Pack a folder of images, .cbr, or .cbz into an Android 4.0.4 friendly .cbz archive."""
    out_cbz = tmp_dir / f"{src.stem}.cbz"
    tmp_dir.mkdir(parents=True, exist_ok=True)
    used_names: set[str] = set()

    def _unique_arcname(rel_name: str, new_ext: str) -> str:
        norm = rel_name.replace("\\", "/").lstrip("/")
        base_stem = str(Path(norm).with_suffix(new_ext))
        candidate = base_stem
        idx = 2
        while candidate.lower() in used_names:
            candidate = str(Path(base_stem).with_name(f"{Path(base_stem).stem}_{idx}{new_ext}"))
            idx += 1
        used_names.add(candidate.lower())
        return candidate

    def _write_dir(root_dir: Path, zout: zipfile.ZipFile) -> int:
        files = [
            p for p in root_dir.rglob("*")
            if p.is_file() and _is_comic_image_name(p.relative_to(root_dir).as_posix())
        ]
        files.sort(key=lambda p: _natural_sort_key(p.relative_to(root_dir).as_posix()))
        count = 0
        for p in files:
            rel = p.relative_to(root_dir).as_posix()
            raw = p.read_bytes()
            data, out_ext = _optimize_image_bytes(raw, p.suffix.lower(), optimize=optimize, max_dim=max_dim)
            zout.writestr(_unique_arcname(rel, out_ext), data, compress_type=zipfile.ZIP_STORED)
            count += 1
        return count

    with zipfile.ZipFile(out_cbz, "w") as zout:
        count = 0
        if src.is_dir():
            count = _write_dir(src, zout)
        elif zipfile.is_zipfile(src):
            with zipfile.ZipFile(src, "r") as zin:
                names = [n for n in zin.namelist() if not n.endswith("/") and _is_comic_image_name(n)]
                names.sort(key=_natural_sort_key)
                for name in names:
                    raw = zin.read(name)
                    ext = Path(name).suffix.lower()
                    data, out_ext = _optimize_image_bytes(raw, ext, optimize=optimize, max_dim=max_dim)
                    zout.writestr(_unique_arcname(name, out_ext), data, compress_type=zipfile.ZIP_STORED)
                    count += 1
        elif src.suffix.lower() == ".cbr":
            extract_dir = tmp_dir / "cbr_extract"
            extract_dir.mkdir(parents=True, exist_ok=True)
            _extract_cbr_to_dir(src, extract_dir)
            count = _write_dir(extract_dir, zout)
        else:
            raise ValueError(f"Formato de quadrinho/mangá não suportado: {src}")

    if count == 0:
        raise RuntimeError(f"Nenhuma imagem encontrada em: {src.name}")
    return out_cbz


def find_companion_media(video_path: Path) -> list[Path]:
    """Find companion .srt subtitles and .audio.<lang>.<ext> files next to a local video."""
    parent = video_path.parent
    if not parent.is_dir():
        return []
    stem = video_path.stem.lower()
    companions: list[Path] = []
    for child in sorted(parent.iterdir(), key=lambda p: p.name.lower()):
        if not child.is_file() or child == video_path:
            continue
        name_lower = child.name.lower()
        if name_lower == f"{stem}.srt" or (name_lower.startswith(f"{stem}.") and name_lower.endswith(".srt")):
            companions.append(child)
        elif name_lower.startswith(f"{stem}.audio.") and child.suffix.lower() in AUDIO_EXTS:
            companions.append(child)
    return companions


def extract_video_companions(src: Path, tmp_dir: Path) -> list[Path]:
    """Extract embedded subtitle tracks and secondary audio tracks using ffprobe/ffmpeg if present."""
    ffprobe = shutil.which("ffprobe")
    ffmpeg = shutil.which("ffmpeg")
    if not (ffprobe and ffmpeg):
        return []

    probe = subprocess.run(
        [ffprobe, "-v", "error", "-show_streams", "-of", "json", str(src)],
        capture_output=True,
        text=True,
        check=False,
    )
    if probe.returncode != 0:
        return []
    try:
        streams = json.loads(probe.stdout).get("streams", [])
    except json.JSONDecodeError:
        return []

    extracted: list[Path] = []
    audio_idx = 0
    sub_idx = 0
    text_codecs = {"subrip", "srt", "ass", "ssa", "mov_text", "webvtt"}

    for stream in streams:
        codec_type = stream.get("codec_type", "")
        codec_name = str(stream.get("codec_name", "")).lower()
        tags = stream.get("tags") or {}
        lang = str(tags.get("language") or tags.get("title") or "").strip().replace(" ", "_")

        if codec_type == "audio":
            if audio_idx > 0:
                tag = lang or f"faixa{audio_idx + 1}"
                out_audio = tmp_dir / f"{src.stem}.audio.{tag}.m4a"
                p = subprocess.run(
                    [
                        ffmpeg, "-y", "-i", str(src),
                        "-map", f"0:a:{audio_idx}", "-vn", "-c:a", "aac", "-b:a", "128k",
                        str(out_audio),
                    ],
                    capture_output=True,
                    check=False,
                )
                if p.returncode == 0 and out_audio.is_file():
                    extracted.append(out_audio)
            audio_idx += 1
        elif codec_type == "subtitle":
            if codec_name in text_codecs:
                tag = lang or f"sub{sub_idx + 1}"
                out_sub = tmp_dir / f"{src.stem}.{tag}.srt"
                p = subprocess.run(
                    [ffmpeg, "-y", "-i", str(src), "-map", f"0:s:{sub_idx}", str(out_sub)],
                    capture_output=True,
                    check=False,
                )
                if p.returncode == 0 and out_sub.is_file() and out_sub.stat().st_size > 0:
                    extracted.append(out_sub)
            sub_idx += 1

    return extracted


def convert_video_for_gt7220s2(src: Path, tmp_dir: Path) -> Path:
    """Transcode video into H.264 Baseline 3.1 MP4 <=800px wide for GT7220S2 hardware decoding."""
    if not shutil.which("ffmpeg"):
        raise RuntimeError("ffmpeg não encontrado. Instale com: sudo apt install ffmpeg")
    out_path = tmp_dir / f"{src.stem}.mp4"
    cmd = [
        "ffmpeg",
        "-y",
        "-i",
        str(src),
        "-map",
        "0:v:0",
        "-map",
        "0:a:0?",
        "-c:v",
        "libx264",
        "-profile:v",
        "baseline",
        "-level",
        "3.1",
        "-pix_fmt",
        "yuv420p",
        "-vf",
        "scale='min(800,iw)':-2",
        "-c:a",
        "aac",
        "-b:a",
        "128k",
        "-movflags",
        "+faststart",
        str(out_path),
    ]
    proc = subprocess.run(cmd, check=False)
    if proc.returncode != 0 or not out_path.exists():
        raise RuntimeError(f"Falha ao converter vídeo: {src}")
    return out_path


def _adb_mkdir_chain(serial: str, remote_dir: str) -> None:
    """Create remote directory hierarchy step-by-step (Android 4.0.4 mkdir has no -p)."""
    parts = [p for p in remote_dir.split("/") if p]
    current = ""
    for idx, part in enumerate(parts):
        current += "/" + part
        if idx < 2:
            continue
        _adb(serial, "shell", f"mkdir {shlex.quote(current)} 2>/dev/null || true", timeout=10.0)


def _adb_push_single(serial: str, local_file: Path, remote_dir: str) -> str:
    remote_path = f"{remote_dir}/{local_file.name}"
    _adb_mkdir_chain(serial, remote_dir)
    print(f"Enviando {local_file.name} -> {remote_path} ...")
    push_proc = _adb(serial, "push", str(local_file), remote_path, timeout=600.0)
    if push_proc.returncode != 0:
        raise RuntimeError(push_proc.stderr.strip() or push_proc.stdout.strip() or "Erro no adb push")
    _adb(
        serial,
        "shell",
        "am",
        "broadcast",
        "-a",
        "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
        "-d",
        f"file://{remote_path}",
        timeout=10.0,
    )
    print(f"OK: {remote_path}")
    return remote_path


def push_file(
    serial: str,
    local_path: Path,
    dest: str,
    convert: bool,
    raw_pdf: bool = False,
    dpi: int = 130,
    genre: str | None = None,
    manga: bool = False,
    max_dim: int = 1200,
) -> None:
    """Push one file (or rendered .bbook / .cbz manga / video + companions) to the tablet."""
    if not local_path.exists():
        raise FileNotFoundError(f"Arquivo não encontrado: {local_path}")

    if local_path.is_dir():
        if local_path.suffix.lower() == ".bbook":
            base_dir = resolve_remote_dir(local_path.name, dest=dest, genre=genre)
            remote_book = f"{base_dir}/{local_path.name}"
            _adb_mkdir_chain(serial, remote_book)
            for child in sorted(local_path.iterdir()):
                if child.is_file():
                    _adb_push_single(serial, child, remote_book)
            return

        has_images = any(
            p.is_file() and _is_comic_image_name(p.relative_to(local_path).as_posix())
            for p in local_path.rglob("*")
        )
        if manga or has_images:
            with tempfile.TemporaryDirectory() as tmp:
                print(f"Empacotando pasta {local_path.name} em .cbz{' (otimizado)' if manga else ''}...")
                cbz_path = convert_comic_to_cbz(local_path, Path(tmp), optimize=manga, max_dim=max_dim)
                remote_dir = resolve_remote_dir(cbz_path.name, dest=dest, genre=genre)
                _adb_push_single(serial, cbz_path, remote_dir)
            return
        raise ValueError(f"Pasta não suportada (apenas .bbook ou imagens de mangá): {local_path}")

    ext = local_path.suffix.lower()
    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        if ext == ".pdf" and not raw_pdf:
            print(f"Convertendo PDF {local_path.name} em páginas rápidas (.bbook)...")
            book_dir = convert_pdf_to_bbook(local_path, tmp_dir, dpi=dpi)
            push_file(serial, book_dir, dest=dest, convert=False, raw_pdf=False, genre=genre)
            return

        if ext == ".cbr" or (ext == ".cbz" and manga):
            print(f"Convertendo/otimizando {local_path.name} para .cbz compatível com o tablet...")
            cbz_path = convert_comic_to_cbz(local_path, tmp_dir, optimize=manga, max_dim=max_dim)
            remote_dir = resolve_remote_dir(cbz_path.name, dest=dest, genre=genre)
            _adb_push_single(serial, cbz_path, remote_dir)
            return

        companions: list[Path] = []
        if ext in VIDEO_EXTS:
            companions.extend(find_companion_media(local_path))

        src_to_push = local_path
        if convert and ext in VIDEO_EXTS:
            companions.extend(extract_video_companions(local_path, tmp_dir))
            print(f"Convertendo {local_path.name} para MP4 (800p Baseline)...")
            src_to_push = convert_video_for_gt7220s2(local_path, tmp_dir)

        remote_dir = resolve_remote_dir(src_to_push.name, dest=dest, genre=genre)
        _adb_push_single(serial, src_to_push, remote_dir)

        seen_names: set[str] = set()
        for comp in companions:
            if comp.name in seen_names:
                continue
            seen_names.add(comp.name)
            # Keep companions right beside the video file in remote_dir
            _adb_push_single(serial, comp, remote_dir)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Envia PDFs (.bbook), vídeos e imagens para o GT7220S2 via ADB.")
    parser.add_argument("files", nargs="*", help="Arquivos locais para enviar")
    parser.add_argument("--dest", choices=["internal", "sd"], default="internal", help="Destino: internal (padrão) ou sd")
    parser.add_argument("--convert", action="store_true", help="Converter vídeos para MP4 H.264 Baseline <=800px e extrair faixas")
    parser.add_argument("--raw-pdf", action="store_true", help="Enviar PDF cru sem converter em páginas .bbook")
    parser.add_argument("--genre", default=None, help="Subpasta de gênero para livros/documentos (ex.: Filosofia)")
    parser.add_argument("--manga", action="store_true", help="Otimizar mangás (.cbz/.cbr ou pasta de imagens) para 1200px JPEG compatível com o tablet")
    parser.add_argument("--dpi", type=int, default=130, help="Resolução DPI ao converter PDF para .bbook (padrão: 130)")
    parser.add_argument("--list", action="store_true", help="Listar arquivos já presentes no tablet")
    parser.add_argument("--serial", default=DEFAULT_SERIAL, help="Serial ADB do tablet")
    args = parser.parse_args(argv)

    if not shutil.which("adb"):
        print("Erro: adb não encontrado.", file=sys.stderr)
        return 1

    if args.list:
        return list_tablet_media(args.serial)

    if not args.files:
        parser.print_help()
        return 1

    for raw in args.files:
        try:
            push_file(
                args.serial,
                Path(raw).expanduser().resolve(),
                dest=args.dest,
                convert=args.convert,
                raw_pdf=args.raw_pdf,
                dpi=args.dpi,
                genre=args.genre,
                manga=args.manga,
            )
        except Exception as exc:
            print(f"Erro em {raw}: {exc}", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())