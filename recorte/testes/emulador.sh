#!/bin/bash
# Usa o app como uma pessoa: toca no campo, digita, aperta enter e lê o que ficou na tela.
adb() { timeout 60 "$(which adb)" "$@"; } # se o celular virtual travar, segue em frente
PK=br.com.vertice.recorte; ruim=0; mkdir -p saida
adb install -r recorte.apk
adb shell settings put secure show_ime_with_hard_keyboard 0
abrir() { adb shell am start -n $PK/.TelaPrincipal >/dev/null; sleep 5; }
foto() { adb exec-out screencap -p > saida/$1.png; }
tela() { for t in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb shell cat /sdcard/u.xml | sed 's/>/>\n/g' && return; sleep 2; done; }
ponto() { tela | grep -E "$1" | tail -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
ver() { # nome, trecho esperado, trecho proibido
  for t in 1 2 3 4 5; do x=$(tela); echo "$x" | grep -qE "$2" && { [ -z "$3" ] || ! echo "$x" | grep -qE "$3"; } && { echo "PASSOU  $1"; return; }; sleep 3; done
  echo "FALHOU  $1"; echo "$x" | grep -oE '(text|content-desc)="[^"]+"' | head -15; ruim=1; foto "falha-$RANDOM"
}
pedir() {
  adb shell input tap $(ponto 'class="android.widget.EditText"'); sleep 2
  adb shell input keyevent KEYCODE_MOVE_END; for i in $(seq 1 6); do adb shell input keyevent 67 67 67 67 67 67 67 67 67 67; done
  for p in $1; do adb shell input text "$p%s"; sleep 0.5; done; adb shell input keyevent 66; sleep ${2:-7}
}
tocar() { adb shell input tap $(ponto "$1"); sleep ${2:-2}; }
galeria() { q=$(adb shell ls /sdcard/Pictures/Referencias | grep -c "$1"); [ "$q" -ge "$2" ] && echo "PASSOU  na galeria: $1" || { echo "FALHOU  na galeria: $1 ($q)"; ruim=1; }; }
puxar() { adb pull "/sdcard/Pictures/Referencias/$(adb shell ls -t /sdcard/Pictures/Referencias | tr -d '\r' | grep "$1" | head -1)" saida/$2 >/dev/null; }
frente() { sleep 4; if adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$1"; then echo "PASSOU  $2"; else echo "FALHOU  $2"; ruim=1; fi; }
memoria() { echo "MEMORIA $1 $(adb shell dumpsys meminfo $PK | grep -m1 "TOTAL PSS" | awk '{print int($3/1024)}') MB"; }
if [ "$1" = 1 ]; then
abrir; ver "tela vazia" "Abra até 3 sites"; foto vazio
pedir "abre example.com e debian.org"; ver "abre dois" 'Site debian.org, na tela'; ver "guarda o primeiro" 'content-desc="Site example.com"'; foto dois
pedir "mostra example"; ver "troca por nome" 'Site example.com, na tela'
pedir "abre rfc-editor.org"; ver "abre terceiro" 'Site rfc-editor.org, na tela'; foto tres
pedir "abre iana.org"; ver "recusa o quarto" "Já tem 3 sites abertos" "Site iana.org"; foto limite
pedir "fecha debian"; ver "fecha só o pedido" 'Site rfc-editor.org, na tela' 'Site debian.org'
pedir "fecha natura"; ver "não fecha o que não está aberto" "não está aberto"; ver "mantém os dois" 'content-desc="Site example.com"'
pedir "fecha"; ver "fecha o da tela" 'Site example.com, na tela' 'Site rfc-editor'
adb shell input tap $(ponto 'content-desc="Fechar example.com"'); sleep 2; ver "fecha pelo x" "Abra até 3 sites"
pedir "abre grao cafe"; ver "nome desconhecido" "Não sei o endereço"
pedir "abre naoexiste-recorte-teste.com.br" 9; ver "site que não existe" "Tentar de novo"; foto erro
pedir "fecha todos"; ver "fecha todos" "Abra até 3 sites"
pedir "abre example.com e debian.org"; adb shell am force-stop $PK; abrir; ver "lembra as abas" 'Site debian.org, na tela'
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 4; ver "gira a tela" 'Site debian.org, na tela'; adb shell settings put system user_rotation 0; sleep 3
adb shell cmd uimode night yes; sleep 3; abrir; foto escuro; adb shell cmd uimode night no
pedir "fecha todos"; pedir "print"; ver "print sem site" "Abra um site antes"
pedir "abre example.com e tira print da tela" 2; ver "print da tela" "Print de example.com salvo"; galeria "example.com_tela" 1
pedir "fecha"; pedir "abre naoexiste-recorte-teste.com.br e tira print da pagina" 9; ver "não fotografa página com erro" "Tentar de novo" "salv"; pedir "fecha"
pedir "abre debian.org" 9; tocar 'text="Print"' 1; ver "vai direto para a imagem" 'text="Página inteira"'; foto pergunta
tocar 'text="Página inteira"' 2; foto fotografando
for t in $(seq 1 15); do tela | grep -q "Página inteira de debian.org" && break; sleep 1; done; [ $t -lt 15 ] && echo "PASSOU  página inteira" || { echo "FALHOU  página inteira"; ruim=1; }
galeria "debian.org_pagina" 1; puxar debian.org_pagina pagina.jpg.png
sleep 6; pedir "print da imagem" 3; ver "modo imagem" "Toque na imagem"; foto escolher
adb shell input swipe 540 1500 540 1100 600; sleep 2; adb shell input tap 540 1150; sleep 2; foto marcada
ver "marcou" "puxe os cantos|Puxe os cantos"
tocar 'text="Salvar imagem"' 1; ver "salva e continua" "Imagem salva em Referencias"; foto continua
adb shell input tap 540 1000; sleep 2; tocar 'text="Salvar imagem"' 1; ver "segunda imagem" "2 imagens salvas"
tocar 'text="Concluir"' 1; ver "conclui" "2 imagens de debian.org salvas"; galeria "debian.org_imagem" 2; puxar debian.org_imagem imagem.png
sleep 6; pedir "print da imagem" 3; tocar 'text="Cancelar"'; ver "cancela" 'text="Print"' "Toque na imagem"
pedir "print da imagem" 3; adb shell input keyevent 4; sleep 2; ver "voltar cancela" 'text="Print"' "Toque na imagem"
pedir "fecha"; pedir "abre example.com" 6
elif [ "$1" = 6 ]; then
abrir; pedir "cria uma pasta clientes no drive" 3; ver "mostra o passo a passo" "Copiar o código"; foto passos
tocar 'text="Copiar o código"' 1; ver "copia o código" 'text="Copiado"'
adb shell input swipe 540 1700 540 500 400; sleep 1; tocar 'class="android.widget.EditText"' 2; adb shell input text "https://exemplo.com/x"; adb shell input keyevent 111; sleep 1; adb shell input swipe 540 1500 540 500 400; sleep 1
tocar 'text="Ligar o Drive"' 2; ver "recusa link errado" "não é o link certo"; foto passos2
tocar 'class="android.widget.EditText"' 1; adb shell input keyevent KEYCODE_MOVE_END; for i in 1 2 3 4; do adb shell input keyevent 67 67 67 67 67 67 67 67; done
adb shell input text "https://script.google.com/macros/s/AKfycbxTESTEDORECORTEAAAAAAAAAA/exec"; adb shell input keyevent 111; sleep 1; adb shell input swipe 540 1500 540 500 400; sleep 1
tocar 'text="Ligar o Drive"' 8; ver "link que não responde" "não respondeu como devia"; foto passos3
tocar 'text="(FECHAR|Fechar)"' 1; ver "fecha e volta" "Abra até 3 sites"
elif [ "$1" = 5 ]; then
vivo() { adb shell pidof $PK >/dev/null && echo "PASSOU  $1" || { echo "FALHOU  $1"; ruim=1; }; }
abrir; ver "oferece o assistente" 'Ligar o “ok assistente”'
pedir "liga o assistente" 3; foto permissao; ver "pede o microfone" "While using the app"; tocar 'text="While using the app"' 3; ver "ligou" "Assistente ligado|Diga: ok assistente"; foto ligado
adb shell cmd package query-services -a android.speech.RecognitionService --brief 2>/dev/null | head; sleep 40; vivo "aguenta escutando"; foto escutando; tela | grep -oE 'text="[^"]*"' | tail -5
pedir "que horas sao" 3; ver "responde as horas" "São [0-9]+ horas|É "
pedir "ok assistente abre example.com" 6; ver "atende pelo nome" 'Site example.com, na tela'
adb shell input keyevent 3; sleep 3; adb shell dumpsys audio | grep -iE "^ *(rec|session).*$PK" | tail -2; abrir; vivo "volta sem cair"
pedir "desliga o assistente" 3; ver "desligou" "desligado"; pedir "fecha todos"; ver "fica desligado" 'Ligar o “ok assistente”'
adb logcat -d | grep -E "TextToSpeech|SpeechRecognizer|RecognitionService" | tail -40
elif [ "$1" = 4 ]; then
fim() { n=0; for t in $(seq 1 45); do x=$(tela); if [ -n "$x" ] && ! echo "$x" | grep -q 'text="Parar"'; then n=$((n+1)); [ $n = 2 ] && break; else n=0; fi; sleep 1; done; }
abrir
adb shell input tap $(ponto 'class="android.widget.EditText"'); sleep 1; adb shell input text "entra%sem%spt.wikipedia.org%se%sprocura%spizza"; sleep 1; adb shell input keyevent 66
sleep 2; foto dedo1; sleep 9; foto dedo3; sleep 3; foto dedo4; fim; foto wiki; ver "procura na Wikipédia" 'izza' 'Não achei'; ver "campo limpo no fim" 'text="Print"' 'text="Parar"'
pedir "sobe ate o topo" 1; fim; pedir "volta" 1; fim; foto voltou; ver "volta a página" 'Site pt.wikipedia.org, na tela'
pedir "toca em xyzxyz" 1; fim; ver "avisa que não achou" "Não achei"
adb shell input tap $(ponto 'text="Ok"'); pedir "fecha todos"
pedir "entra na apple e procura ipad" 0; ver "mostra o Parar" 'text="Parar"'; adb shell input tap $(ponto 'text="Parar"'); sleep 1; ver "para quando pede" 'Parei|text="Enviar"|text="Print"' 'text="Parar"'; pedir "fecha todos"
pedir "entra na natura e procura perfume" 14; foto dedo2; fim; foto natura; ver "procura na Natura" '452|resultados encontrados|[Pp]erfume|[Pp]arfum|deo ' 'Não achei|na frente|Não consegui'
pedir "fecha todos"; pedir "entra na apple e procura ipad" 1; fim; foto appleb; ver "procura na Apple" 'text="[^"]*iPad' 'Não achei|na frente|Não consegui'
pedir "fecha todos"; pedir "entra em debian.org e toca em Why Debian e rola ate o fim" 1; fim; foto tocou; ver "toca no link" 'Site debian.org, na tela' 'Não achei|na frente|Não consegui'
elif [ "$1" = 3 ]; then
abrir; foto vazio
pedir "abre o maps" 5; frente com.google.android.apps.maps "abre o Maps"; abrir
pedir "abre waze"; ver "avisa que falta o app" "Não achei o app waze"; foto faltaapp
pedir "abre o app calendar" 5; frente com.google.android.calendar "abre app pelo nome"; abrir
pedir "abre photos" 5; frente com.google.android.apps.photos "abre app sem dizer app"; abrir
pedir "abre o chrome" 3; frente com.android.chrome "abre o Chrome"; abrir
pedir "abre example.com no chrome" 3; frente com.android.chrome "abre site no Chrome"; abrir
adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null; sleep 5; tocar 'text="Use without an account"' 5; p=$(ponto 'text="No thanks"|text="Got it"'); [ -n "$p" ] && adb shell input tap $p; sleep 2; abrir
pedir "abre pelo chrome o site do promptmotion" 10; frente com.android.chrome "abre o promptmotion no Chrome"; ver "endereço do promptmotion" 'prompt-motion.com'; foto prompt; abrir
pedir "procura pizzaria no maps" 9; frente com.google.android.apps.maps "busca no Maps"; foto maps; abrir
pedir "procura barbearia no youtube" 9; frente "com.google.android.youtube\|com.android.chrome" "busca no YouTube"; foto youtube; abrir
pedir "waze para avenida paulista"; ver "avisa que falta o Waze" "Waze não está instalado"
pedir "abre calender" 5; frente com.google.android.calendar "nome com letra errada"; abrir
pedir "abre magazine luiza no chrome" 8; frente com.android.chrome "site desconhecido vai para a pesquisa"; ver "pesquisa o nome" 'magazine'; abrir
else
abrir; pedir "abre apple" 9; memoria antes
for v in 1 2 3; do
  pedir "print da pagina inteira" 3; for t in $(seq 1 60); do tela | grep -qE "Página inteira de|Salvei só" && break; sleep 1; done; echo "TEMPO apple $t"; [ $t -lt 60 ] && echo "PASSOU  página inteira da Apple $v" || { echo "FALHOU  página inteira da Apple $v"; ruim=1; }; memoria "depois $v"; foto applefim; galeria "apple.com_pagina" 1; puxar apple.com_pagina.*_1 applepag.png
  sleep 4
done
pedir "fecha"; pedir "abre example.com" 6
adb shell input tap $(ponto 'content-desc="Falar o pedido"'); sleep 5; foto voz
adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity'; adb shell input keyevent 4; sleep 2; abrir; ver "volta da voz" 'Site example.com, na tela'
pedir "abre apple e o drive" 6
if adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -qE 'com.google.android.apps.docs|gms'; then echo "PASSOU  abre o drive"; else echo "FALHOU  abre o drive"; adb shell pm list packages | grep apps.docs; adb shell dumpsys activity activities | grep -m2 -i resumed; ruim=1; fi
foto drive; abrir; pedir "fecha todos"
pedir "pesquisa confeitaria sao paulo" 10; ver "pesquisa assunto" 'text="confeitaria sao paulo"'; foto pesquisa
pedir "pesquisa perfume" 8; ver "reaproveita a aba" 'text="perfume"' 'text="confeitaria sao paulo"'
pedir "abre apple"; ver "apple aberta ao voltar" 'Site apple.com, na tela'; sleep 6; foto apple
fi
adb logcat -d | grep -A20 'FATAL EXCEPTION' | grep -A20 "$PK" | head -40
sudo apt-get install -y imagemagick >/dev/null 2>&1
for f in passos passos2 passos3 permissao ligado escutando maps youtube prompt dedo1 dedo2 dedo3 dedo4 wiki voltou natura appleb tocou faltaapp vazio pergunta fotografando pagina.jpg marcada continua imagem applefim applepag $(cd saida; ls falha* 2>/dev/null | sed 's/.png//' | head -4); do [ -f saida/$f.png ] && convert saida/$f.png -resize 260x -crop 260x2200+0+0 +repage -quality 40 saida/$f.jpg && echo "IMG $f.jpg $(base64 -w0 saida/$f.jpg)"; done
exit $ruim
