#!/usr/bin/env bash
# Instala o APK, abre o app, passa pelas abas e falha se o app fechar ou der erro.
set -x
PACOTE=dev.kyora.seiten
adb install -r app.apk || exit 1
adb shell pm grant $PACOTE android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell monkey -p $PACOTE -c android.intent.category.LAUNCHER 1
sleep 25
mkdir -p telas
adb exec-out screencap -p > telas/0-abertura.png
# Primeira abertura do Mihon mostra a tela de boas-vindas; toca no meio e embaixo para seguir.
LARG=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
ALT=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f2)
for i in 1 2 3; do
  adb shell input tap $((LARG * 8 / 10)) $((ALT - ALT / 12))
  sleep 3
  adb exec-out screencap -p > telas/1-boas-vindas-$i.png
done
Y=$((ALT - ALT / 22))
for i in 0 1 2 3 4; do
  adb shell input tap $((LARG * (2 * i + 1) / 10)) $Y
  sleep 3
  adb exec-out screencap -p > telas/2-aba-$i.png
done
adb logcat -d > logcat.txt
echo "===== ERROS ====="
grep -E "FATAL|E AndroidRuntime" logcat.txt | head -60
if ! adb shell pidof $PACOTE; then
  echo "FALHA: o app não está rodando"
  exit 1
fi
if grep -q "FATAL EXCEPTION" logcat.txt; then
  echo "FALHA: o app quebrou"
  grep -A30 "FATAL EXCEPTION" logcat.txt | head -60
  exit 1
fi
echo "OK: o app abriu e continua rodando"
