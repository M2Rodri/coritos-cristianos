#!/usr/bin/env bash
# Compila el APK definitivo (reducido por R8) con una llave desechable y comprueba que abre en el emulador.
set -euo pipefail

llave=$(mktemp -d)/llave.p12
export LLAVE_ARCHIVO=$llave LLAVE_CLAVE=desechable
keytool -genkeypair -storetype PKCS12 -keystore "$llave" -alias coritos -storepass "$LLAVE_CLAVE" \
  -keyalg RSA -keysize 2048 -validity 1 -dname CN=prueba
./gradlew assembleRelease
ls -l app/build/outputs/apk/release

adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -W -n com.m2rodri.coritos/.MainActivity
for _ in $(seq 20); do
  sleep 2
  adb shell uiautomator dump /sdcard/pantalla.xml > /dev/null 2>&1 || true
  # Recién instalada, primero sale la bienvenida.
  if adb shell cat /sdcard/pantalla.xml | grep -qE 'Recopilación|Empezar'; then
    adb exec-out screencap -p > app/build/definitivo.png
    # La ficha de la app en Ajustes muestra el ícono tal como lo dibuja Android.
    adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.m2rodri.coritos
    sleep 5
    adb exec-out screencap -p > app/build/icono.png
    exit 0
  fi
done
echo "El APK definitivo no mostró la pantalla de inicio" >&2
adb logcat -d | grep -A 30 AndroidRuntime >&2 || true
exit 1
