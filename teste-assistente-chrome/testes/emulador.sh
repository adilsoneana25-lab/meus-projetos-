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
adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 6; adb exec-out screencap -p > saida/tela-desligado.png
adb shell settings put secure enabled_accessibility_services $PK/$PK.ServicoChrome
adb shell settings put secure accessibility_enabled 1
sleep 20
rel() { adb shell run-as $PK cat shared_prefs/teste.xml 2>/dev/null | sed 's/&#10;/\n/g'; }
pedidos() { rel | grep -c 'Pedido: '; }
pedir() { # texto, limite em segundos, trecho esperado
  antes=$(pedidos); n=$((n+1))
  for t in 1 2 3; do
    adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 5
    adb shell input text "${1// /%s}"; sleep 2; adb shell input keyevent 66; sleep 3
    [ "$(pedidos)" -gt "$antes" ] && break
    adb exec-out screencap -p > saida/$n-tentativa$t.png
  done
  for t in $(seq 1 $(($2/3))); do
    ult=$(rel | awk '/Pedido: /{b=""} {b=b $0 "\n"} END{printf "%s", b}')
    echo "$ult" | grep -q -e "$3" -e "ERRO  " -e "NÃO  " && break; sleep 3
  done
  adb exec-out screencap -p > saida/$n.png
  if echo "$ult" | grep -q "$3"; then echo "PASSOU  $1"; else echo "FALHOU  $1  (esperado: $3)"; ruim=1; fi
  sleep 2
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
# digitando no painel por cima do Chrome
flutuante() { # texto, trecho esperado, nome da foto
  certos=$(rel | grep -c "Pedido: $1\$")
  for t in 1 2 3; do
    adb shell input tap 944 1264; sleep 5
    for p in $1; do adb shell input text "$p%s"; sleep 1; done
    adb exec-out screencap -p > saida/$3.png; adb shell input keyevent 66; sleep 3
    [ "$(rel | grep -c "Pedido: $1\$")" -gt "$certos" ] && break
    adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 2 # fecha teclado e painel
  done
  for t in $(seq 1 20); do ult=$(rel | awk '/Pedido: /{b=""} {b=b $0 "\n"} END{printf "%s", b}'); echo "$ult" | grep -q -e "$2" -e "NÃO  " && break; sleep 2; done
  if echo "$ult" | grep -q "$2"; then echo "PASSOU  painel: $1"; else echo "FALHOU  painel: $1"; ruim=1; fi; sleep 3
}
adb shell am start -a android.intent.action.VIEW -d https://www.iana.org/domains com.android.chrome >/dev/null; sleep 8
flutuante "abre example.com e wikipedia.org" "Abri wikipedia.org" painel1
flutuante "print" "Print salvo" painel2
flutuante "fecha wikipedia.org e example.com" "Fechei example.com" painel3
for i in 1 2 3; do pedir "abre example.com e wikipedia.org e rfc-editor.org" 60 "Abri rfc-editor.org"; pedir "fecha example.com e rfc-editor.org e wikipedia.org" 50 "Fechei wikipedia.org"; done
echo ---- relatorio; rel
adb shell ls -l /sdcard/Pictures/Referencias
adb pull /sdcard/Pictures/Referencias saida/ >/dev/null
adb logcat -d | grep -A25 'FATAL EXCEPTION' | head -60
adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 4; adb exec-out screencap -p > saida/tela-ligado.png
sudo apt-get install -y imagemagick >/dev/null 2>&1
for f in saida/*.png; do convert "$f" -resize 270x -quality 40 "${f%.png}.jpg"; done
for f in saida/{tela-desligado,tela-ligado,painel1,painel2,1}.jpg; do [ -f "$f" ] && echo "IMG $(basename $f) $(base64 -w0 "$f")"; done
exit $ruim
