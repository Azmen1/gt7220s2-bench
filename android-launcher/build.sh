#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
SERIAL="${GT7220S2_SERIAL:-F200000000000000}"

BUILD_DIR="$DIR/build"
GEN_DIR="$BUILD_DIR/gen"
CLASSES_DIR="$BUILD_DIR/classes"
KEYSTORE="$DIR/bench-launcher.jks"
FINAL_APK="$BUILD_DIR/bench-launcher.apk"

if [ ! -f "$ANDROID_JAR" ]; then
    echo "ERRO: android.jar nao encontrado em $ANDROID_JAR" >&2
    exit 1
fi

rm -rf "$BUILD_DIR"
mkdir -p "$GEN_DIR" "$CLASSES_DIR"

if [ ! -f "$KEYSTORE" ]; then
    echo "[1/5] Gerando keystore local..."
    keytool -genkeypair -noprompt \
        -alias bench \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -keystore "$KEYSTORE" \
        -storepass bench123 -keypass bench123 \
        -dname "CN=BenchLauncher, O=GT7220S2, C=BR"
fi

echo "[2/5] Empacotando recursos com aapt..."
aapt package -f -m \
    -M "$DIR/AndroidManifest.xml" \
    -S "$DIR/res" \
    -I "$ANDROID_JAR" \
    -J "$GEN_DIR" \
    -F "$BUILD_DIR/resources.ap_"

echo "[3/5] Compilando fontes Java (bytecode Java 8 / API 15)..."
mapfile -t JAVA_FILES < <(find "$DIR/src" "$GEN_DIR" -name '*.java' | sort)
javac -source 8 -target 8 \
    -encoding UTF-8 \
    -bootclasspath "$ANDROID_JAR" \
    -d "$CLASSES_DIR" \
    "${JAVA_FILES[@]}"

echo "[4/5] Convertendo classes para DEX (dalvik-exchange min-sdk 15)..."
dalvik-exchange --dex \
    --min-sdk-version=15 \
    --output="$BUILD_DIR/classes.dex" \
    "$CLASSES_DIR"

echo "[5/5] Montando, alinhando e assinando APK (v1 JAR para Android 4.0.4)..."
cp "$BUILD_DIR/resources.ap_" "$BUILD_DIR/unsigned.apk"
(cd "$BUILD_DIR" && aapt add unsigned.apk classes.dex >/dev/null)

zipalign -f 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

apksigner sign \
    --min-sdk-version 15 \
    --v1-signing-enabled true \
    --v2-signing-enabled false \
    --ks "$KEYSTORE" \
    --ks-key-alias bench \
    --ks-pass pass:bench123 \
    --key-pass pass:bench123 \
    --out "$FINAL_APK" \
    "$BUILD_DIR/aligned.apk"

apksigner verify --min-sdk-version 15 "$FINAL_APK"
ls -lh "$FINAL_APK"

if [ "${1:-}" = "--install" ]; then
    echo "Instalando via adb em $SERIAL..."
    adb -s "$SERIAL" install -r "$FINAL_APK"
fi
