#!/bin/bash
# Usa o app como uma pessoa: toca no campo, digita, aperta enter e lê o que ficou na tela.
PK=br.com.vertice.recorte; ruim=0; mkdir -p saida
adb install -r recorte.apk
adb shell settings put secure show_ime_with_hard_keyboard 0
abrir() { adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 5; }
foto() { adb exec-out screencap -p > saida/$1.png; }
tela() { for t in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb shell cat /sdcard/u.xml | sed 's/>/>\n/g' && return; sleep 2; done; }
ponto() { tela | grep -m1 -E "$1" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
ver() { # nome, trecho esperado, trecho proibido
  for t in 1 2 3 4 5; do x=$(tela); echo "$x" | grep -qE "$2" && { [ -z "$3" ] || ! echo "$x" | grep -qE "$3"; } && { echo "PASSOU  $1"; return; }; sleep 3; done
  echo "FALHOU  $1"; echo "$x" | grep -oE '(text|content-desc)="[^"]+"' | head -15; ruim=1; foto "falha-$RANDOM"
}
pedir() {
  adb shell input tap $(ponto 'class="android.widget.EditText".*recorte|recorte.*class="android.widget.EditText"'); sleep 2
  adb shell input keyevent KEYCODE_MOVE_END; for i in $(seq 1 6); do adb shell input keyevent 67 67 67 67 67 67 67 67 67 67; done
  for p in $1; do adb shell input text "$p%s"; sleep 0.5; done; adb shell input keyevent 66; sleep ${2:-7}
}
abrir; ver "tela vazia" "Abra até 3 sites"; foto vazio
pedir "abre example.com e wikipedia.org"; ver "abre dois" 'Site wikipedia.org, na tela'; ver "guarda o primeiro" 'content-desc="Site example.com"'; foto dois
pedir "mostra example"; ver "troca por nome" 'Site example.com, na tela'
pedir "abre rfc-editor.org"; ver "abre terceiro" 'Site rfc-editor.org, na tela'; foto tres
pedir "abre iana.org"; ver "recusa o quarto" "Já tem 3 sites abertos" "Site iana.org"; foto limite
pedir "fecha wikipedia"; ver "fecha só o pedido" 'Site rfc-editor.org, na tela' 'Site wikipedia.org'
pedir "fecha natura"; ver "não fecha o que não está aberto" "não está aberto"; ver "mantém os dois" 'content-desc="Site example.com"'
pedir "fecha"; ver "fecha o da tela" 'Site example.com, na tela' 'Site rfc-editor'
adb shell input tap $(ponto 'content-desc="Fechar example.com"'); sleep 2; ver "fecha pelo x" "Abra até 3 sites"
pedir "abre grao cafe"; ver "nome desconhecido" "Não sei o endereço"
pedir "abre naoexiste-recorte-teste.com.br" 9; ver "site que não existe" "Tentar de novo"; foto erro
pedir "fecha todos"; ver "fecha todos" "Abra até 3 sites"
pedir "abre example.com e wikipedia.org"; adb shell am force-stop $PK; abrir; ver "lembra as abas" 'Site wikipedia.org, na tela'
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 4; ver "gira a tela" 'Site wikipedia.org, na tela'; adb shell settings put system user_rotation 0; sleep 3
adb shell cmd uimode night yes; sleep 3; abrir; foto escuro; adb shell cmd uimode night no
pedir "abre apple e o drive" 6
if adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -qE 'com.google.android.apps.docs|gms'; then echo "PASSOU  abre o drive"; else echo "FALHOU  abre o drive"; adb shell pm list packages | grep apps.docs; adb shell dumpsys activity activities | grep -m2 -i resumed; ruim=1; fi
foto drive; abrir; ver "apple aberta ao voltar" 'Site apple.com, na tela'; sleep 6; foto apple
adb logcat -d | grep -A20 'FATAL EXCEPTION' | grep -A20 "$PK" | head -40
sudo apt-get install -y imagemagick >/dev/null 2>&1
for f in vazio dois limite erro escuro drive apple $(cd saida; ls falha* 2>/dev/null | sed 's/.png//' | head -2); do [ -f saida/$f.png ] && convert saida/$f.png -resize 300x -quality 45 saida/$f.jpg && echo "IMG $f.jpg $(base64 -w0 saida/$f.jpg)"; done
exit $ruim
