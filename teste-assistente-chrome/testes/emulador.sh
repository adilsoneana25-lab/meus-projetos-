#!/bin/bash
# Usa o app como uma pessoa usaria: digita no campo e aperta "ir". Depois confere o relatório.
PK=br.com.vertice.testechrome
mkdir -p saida
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm list packages | grep com.android.chrome || { echo "Imagem sem Chrome"; exit 1; }
adb shell dumpsys package com.android.chrome | grep versionName | head -1
adb shell 'echo "chrome --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
adb shell am set-debug-app --persistent com.android.chrome
adb shell pm grant com.android.chrome android.permission.POST_NOTIFICATIONS
adb shell settings put secure enabled_accessibility_services $PK/$PK.ServicoChrome
adb shell settings put secure accessibility_enabled 1
sleep 5
rel() { adb shell run-as $PK cat shared_prefs/teste.xml 2>/dev/null; }
pedir() { # texto, segundos, trecho esperado
  adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 4
  adb shell input text "${1// /%s}"; sleep 1; adb shell input keyevent 66
  sleep $2; n=$((n+1)); adb exec-out screencap -p > saida/$n.png
  if rel | tail -n 30 | grep -v 'Pedido:' | grep '  ' | tail -1 | grep -q "$3"; then echo "PASSOU  $1"; else echo "FALHOU  $1  (esperado: $3)"; ruim=1; fi
}
n=0; ruim=0
# aba da própria pessoa: o app nunca pode fechar
adb shell am start -a android.intent.action.VIEW -d https://www.iana.org/help com.android.chrome >/dev/null; sleep 15
adb exec-out screencap -p > saida/chrome-inicial.png
pedir "abre example.com e wikipedia.org" 45 "Abri wikipedia.org"
pedir "print example.com" 25 "Print salvo"
pedir "fecha example.com" 25 "Fechei example.com"
adb shell am start -a android.intent.action.VIEW -d https://www.iana.org/about com.android.chrome >/dev/null; sleep 10
pedir "fecha" 15 "aberto por mim"
pedir "print wikipedia.org e fecha" 35 "Fechei wikipedia.org"
pedir "abre grao cafe" 8 "sei o endere"
for i in 1 2 3; do pedir "abre example.com e wikipedia.org e rfc-editor.org" 60 "Abri rfc-editor.org"; pedir "fecha example.com e rfc-editor.org e wikipedia.org" 50 "Fechei wikipedia.org"; done
echo ---- relatorio; rel | sed 's/&#10;/\n/g'
adb shell ls -l /sdcard/Pictures/Referencias
adb pull /sdcard/Pictures/Referencias saida/ >/dev/null
adb logcat -d | grep -A25 'FATAL EXCEPTION' | head -60
exit $ruim
