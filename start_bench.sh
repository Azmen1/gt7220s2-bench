#!/usr/bin/env bash
set -euo pipefail

APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERIAL="${GT7220S2_SERIAL:-F200000000000000}"
PORT="${GT7220S2_PORT:-8765}"
LOG_FILE="/tmp/gt7220s2-bench.log"

if ! curl -fsS "http://127.0.0.1:${PORT}/api/health" >/dev/null 2>&1; then
  nohup python3 "${APP_DIR}/server.py" --host 0.0.0.0 --port "${PORT}" >"${LOG_FILE}" 2>&1 &
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    if curl -fsS "http://127.0.0.1:${PORT}/api/health" >/dev/null 2>&1; then
      break
    fi
    sleep 0.3
  done
fi

HOST_IP="$(python3 -c "import sys; sys.path.insert(0, '${APP_DIR}'); import server; print(server.get_host_ip())")"
URL="http://${HOST_IP}:${PORT}"
echo "Painel disponível em: ${URL}"

if command -v adb >/dev/null 2>&1 && adb devices | grep -q "^${SERIAL}[[:space:]]\+device"; then
  adb -s "${SERIAL}" shell 'for p in com.google.android.apps.maps com.google.android.gm com.android.vending com.google.android.gsf com.google.android.talk com.google.android.voicesearch; do am force-stop "$p"; done; am kill-all' >/dev/null 2>&1 || true
  if adb -s "${SERIAL}" shell pm list packages | grep -q "com.pitter.benchlauncher"; then
    adb -s "${SERIAL}" shell am start -n com.pitter.benchlauncher/.MainActivity >/dev/null
    echo "Bench Launcher aberto no tablet (${SERIAL})."
  else
    adb -s "${SERIAL}" shell am start -a android.intent.action.VIEW -d "${URL}" >/dev/null
    echo "Painel aberto no navegador do tablet (${SERIAL})."
  fi
else
  echo "Tablet (${SERIAL}) não detectado via ADB no momento — abra ${URL} no tablet."
fi
