# GT7220S2 Bench Toolkit

A complete toolkit to repurpose a **GT7220S2 tablet (Android 4.0.4 / API 15)** into a **real-time Linux PC bench monitor** with a **native Android launcher** (dedicated home screen for connected use or 100% offline reading, videos, images, and Digital TV).

---

## Screenshots on the Tablet (GT7220S2)

| Live Panel (`PAINEL`) | Full-Width Graphs (`GRÁFICOS`) |
| :---: | :---: |
| ![Live bench monitor on GT7220S2](docs/media/tablet_pc_panel_live.gif) | ![Live full-width graphs on GT7220S2](docs/media/tablet_pc_graphs_live.gif) |

| Launcher (`MainActivity`) | Panel (`PcPanelActivity`) | Graphs (`GRÁFICOS`) |
| :---: | :---: | :---: |
| ![Launcher home on GT7220S2](docs/media/tablet_launcher_home.png) | ![PC panel on GT7220S2](docs/media/tablet_pc_panel.png) | ![Full-width graphs on GT7220S2](docs/media/tablet_pc_graphs.png) |

| Offline Hub (`FileHubActivity`) | Library (`ReadingListActivity`) |
| :---: | :---: |
| ![Offline media hub on GT7220S2](docs/media/tablet_file_hub.png) | ![Reading library on GT7220S2](docs/media/tablet_reading_list.png) |

---

## 1. Bench Server (`server.py` + `static/index.html`)

- **Zero-dependency live monitor** (Python 3 stdlib + HTTP on port `8765`, restricted to the private local network):
  - **4 top summary cards:** CPU (`%` + real temperature), RAM (`used / total`, cache, and swap), free disk space, and PC audio via PipeWire (`wpctl`).
  - **4 real-time GNOME System Monitor-style graphs** (60 s rolling window via 2D `<canvas>`): CPU cores, Memory/Swap, Network (`↓ RX` / `↑ TX`), and Disk (`Read` / `Write`), plus a full-width **`GRÁFICOS`** (Graphs) tab.
  - **8 Stream Deck-style touch buttons:** `VOL -`, `VOL +`, `MUDO` (Mute), `LIMPAR TAB` (kills background apps on the tablet via ADB), `TERMINAL`, `ARQUIVOS` (Files), `VS CODE`, and `ATUALIZAR` (Refresh).
  - Compatible with legacy Android 4.0.4 WebKit (ES5 + classic CSS) with a scaled `?app=1` mode for the native app.

Start the server and open the panel on the connected tablet:

```bash
./start_bench.sh
```

> If your firewall (`ufw`) blocks port `8765` on the local network, allow only your LAN subnet:
> `sudo ufw allow from 192.168.2.0/24 to any port 8765 proto tcp`

---

## 2. Native Android 4.0.4 Launcher (`android-launcher/`)

Official app + Home launcher (`CATEGORY_HOME`) written in pure Java compatible with **Android 4.0.4 (API 15)**, built without Android Studio:

- **Top bar:** Wi-Fi status, battery (with charging indicator `%+`), clock, and settings (`⚙`).
- **Home screen (`MainActivity`):** 2 centered tiles — **`PC PANEL`** (with green/red dot showing whether the PC is online) and **`file`**.
- **Screen 1 — `PC PANEL` (`PcPanelActivity`):** fullscreen view with `FLAG_KEEP_SCREEN_ON`, `LOW_PROFILE` system bar mode, and an automatic reconnect screen when the PC is offline.
- **Screen 2 — `FILE` (`FileHubActivity`):** offline hub featuring **`Leitura`** (Reading), **`Vídeos`** (Videos), **`Imagens`** (Images), and **`TV Digital`** (`com.telechips.android.isdbt`).
  - **Genre-organized Library (`ReadingListActivity`):** horizontal filter bar (`All`, genres, and `Uncategorized`), long-press genre assignment/creation, and automatic subfolder detection (e.g. `/mnt/sdcard/documents/Philosophy/`).
  - **Built-in Reader (`ReaderActivity`):** opens `.epub` books (EPUB 2/3 with chapters, TOC, embedded images, and chapter/scroll memory), `.cbz` comics/manga (with **RTL Manga Mode** and natural page sorting), `.bbook` folders (converted PDFs), and `.txt`/`.md`/`.html` files; remembers reading position to **"Continue where you left off"**, supports **Dark/Light mode**, **Sepia reading mode**, font sizing, brightness control, and **double-tap / single-tap** control toggling.
  - **Video Player (`VideoPlayerActivity`):** remembers timestamp to **"Continue where you left off"**, supports `.srt` subtitles and synced extra audio tracks, Volume/Brightness controls in the gear menu, and **double-tap to pause / switch tracks**.
- **Rotation:** automatic sensor rotation (`sensorLandscape` on panel/hub/video and `fullSensor` on reading/images) plus a manual **`Invertida 180°`** (180° upside-down / cable-bottom) lock inside the `⚙` menu.

### Build and install without Android Studio (Ubuntu/Debian)

```bash
sudo apt install -y openjdk-17-jdk-headless aapt dalvik-exchange zipalign apksigner android-sdk-platform-23
chmod +x android-launcher/build.sh
./android-launcher/build.sh --install
```

After installing, press the **Home** button on the tablet and choose **Bench Launcher → Always**.

---

## 3. Send PDFs, Videos, and Images (`send_to_tablet.py`)

Send `.cbz`/`.cbr` comics or image folders (`--manga` optimizes scans to `<=1200px` JPEG and converts WebP for Android 4.0.4 compatibility):

```bash
./send_to_tablet.py --manga volume01.cbz
./send_to_tablet.py --manga ./chapter_01/
```

Send `.epub` books (read natively with chapters and TOC), optionally organized into a genre subfolder:

```bash
./send_to_tablet.py book.epub
./send_to_tablet.py --genre "Philosophy" book.epub
```

Send a PDF (converted via `pdftoppm` into fast `.bbook` pages for the native reader):

```bash
./send_to_tablet.py datasheet.pdf
```

Send a raw PDF without conversion (opens in an external reader):

```bash
./send_to_tablet.py --raw-pdf document.pdf
```

Send a video to internal storage or the SD card (`--dest sd`), converting to MP4 H.264 Baseline `<=800px` and extracting `.srt` subtitles and extra audio tracks (`ffmpeg`/`ffprobe`):

```bash
./send_to_tablet.py --convert lecture.mkv
./send_to_tablet.py --dest sd --convert movie.mkv
```

List media currently stored on the tablet:

```bash
./send_to_tablet.py --list
```

---

## 4. Tests

```bash
python3 -m unittest discover -s tests -v
```

---

## License

Distributed under the **MIT License** — see [LICENSE](LICENSE).
