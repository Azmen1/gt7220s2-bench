# GT7220S2 Bench Toolkit

Conjunto completo para transformar um tablet **GT7220S2 (Android 4.0.4 / API 15)** em **painel de bancada em tempo real do PC Linux** com **Launcher Android nativo** (tela inicial dedicada para uso conectado ou 100% offline para leitura, vídeos, imagens e TV Digital).

---

## Capturas no Tablet (GT7220S2)

| Painel ao vivo (`PAINEL`) | Gráficos em largura total (`GRÁFICOS`) |
| :---: | :---: |
| ![Painel de bancada ao vivo no GT7220S2](docs/media/tablet_pc_panel_live.gif) | ![Gráficos ao vivo no GT7220S2](docs/media/tablet_pc_graphs_live.gif) |

| Launcher (`MainActivity`) | Painel (`PcPanelActivity`) | Gráficos (`GRÁFICOS`) |
| :---: | :---: | :---: |
| ![Launcher Home no GT7220S2](docs/media/tablet_launcher_home.png) | ![Painel PC no GT7220S2](docs/media/tablet_pc_panel.png) | ![Gráficos em largura total no GT7220S2](docs/media/tablet_pc_graphs.png) |

| Central Offline (`FileHubActivity`) | Biblioteca (`ReadingListActivity`) |
| :---: | :---: |
| ![Central Offline no GT7220S2](docs/media/tablet_file_hub.png) | ![Biblioteca de Leitura no GT7220S2](docs/media/tablet_reading_list.png) |

---

## 1. Servidor de Bancada (`server.py` + `static/index.html`)

- **Monitor ao vivo sem dependências externas** (Python 3 padrão + HTTP na porta `8765`, restrito à rede local privada):
  - **4 cards superiores:** CPU (`%` + temperatura real), RAM (`usada / total`, cache e swap), Disco livre e Áudio do PC via PipeWire (`wpctl`).
  - **4 gráficos em tempo real estilo GNOME System Monitor** (janela de 60 s via `<canvas>` 2D): núcleos da CPU, Memória/Swap, Rede (`↓ RX` / `↑ TX`) e Disco (`Leitura` / `Escrita`), com aba **`GRÁFICOS`** em largura total.
  - **8 botões de toque estilo Stream Deck:** `VOL -`, `VOL +`, `MUDO`, `LIMPAR TAB` (limpa apps em segundo plano no tablet via ADB), `TERMINAL`, `ARQUIVOS`, `VS CODE` e `ATUALIZAR`.
  - Compatível com Android 4.0.4 WebKit legado (ES5 + CSS clássico) e modo ampliado `?app=1` para o app nativo.

Para iniciar o servidor e abrir o painel no tablet conectado:

```bash
./start_bench.sh
```

> Se o firewall (`ufw`) bloquear a porta `8765` na rede local, libere apenas a sub-rede da sua LAN:
> `sudo ufw allow from 192.168.2.0/24 to any port 8765 proto tcp`

---

## 2. Launcher Nativo Android 4.0.4 (`android-launcher/`)

App + Launcher oficial (`CATEGORY_HOME`) escrito em Java puro compatível com **Android 4.0.4 (API 15)**, compilado sem Android Studio:

- **Barra superior:** Wi-Fi, bateria (com indicação de carga `%+`), relógio e configurações (`⚙`).
- **Tela Inicial (`MainActivity`):** 2 cartões centralizados — **`PC PANEL`** (com bolinha verde/vermelha indicando se o PC está online) e **`file`**.
- **Tela 1 — `PC PANEL` (`PcPanelActivity`):** tela cheia com `FLAG_KEEP_SCREEN_ON`, modo `LOW_PROFILE` na barra do sistema e tela de reconexão automática se o PC estiver desligado.
- **Tela 2 — `FILE` (`FileHubActivity`):** central offline com **`Leitura`**, **`Vídeos`**, **`Imagens`** e **`TV Digital`** (`com.telechips.android.isdbt`).
  - **Leitor embutido (`ReaderActivity`):** abre pastas `.bbook` (PDF convertido) e arquivos `.txt`/`.md`/`.html`, salva posição para **"Continuar de onde parou"**, suporta **Modo Escuro/Claro**, **Modo Leitura (sépia)**, controle de brilho, e exibe/oculta controles por **duplo clique / 1 clique**.
  - **Player de Vídeo (`VideoPlayerActivity`):** salva minuto/segundo para **"Continuar de onde parou"**, suporta legendas `.srt` e faixas extras de áudio sincronizadas, Volume/Brilho na engrenagem e **duplo clique para pausar/trocar faixas**.
- **Rotação:** automática por sensor (`sensorLandscape` no painel/hub/vídeo e `fullSensor` em leitura/imagens) + trava manual **`Invertida 180° (cabo embaixo)`** na engrenagem `⚙`.

### Compilar e instalar sem Android Studio (Ubuntu/Debian)

```bash
sudo apt install -y openjdk-17-jdk-headless aapt dalvik-exchange zipalign apksigner android-sdk-platform-23
chmod +x android-launcher/build.sh
./android-launcher/build.sh --install
```

Depois de instalar, toque no botão **Home** no tablet e escolha **Bench Launcher → Sempre**.

---

## 3. Enviar PDFs, Vídeos e Imagens (`send_to_tablet.py`)

Enviar PDF (convertido via `pdftoppm` em páginas rápidas `.bbook` para o leitor nativo):

```bash
./send_to_tablet.py datasheet.pdf
```

Enviar PDF puro sem converter (abre no leitor externo):

```bash
./send_to_tablet.py --raw-pdf documento.pdf
```

Enviar vídeo para a memória interna ou cartão SD (`--dest sd`), convertendo para MP4 H.264 Baseline <=800px e extraindo legendas `.srt` e faixas de áudio extras (`ffmpeg`/`ffprobe`):

```bash
./send_to_tablet.py --convert aula.mkv
./send_to_tablet.py --dest sd --convert filme.mkv
```

Listar mídia já armazenada no tablet:

```bash
./send_to_tablet.py --list
```

---

## 4. Testes

```bash
python3 -m unittest discover -s tests -v
```
