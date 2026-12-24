# Recorte: planejamento

**Objetivo:** juntar referências de sites no celular por comando digitado (ou falado no microfone do teclado).

**Decisões do Adilson (24/12/2026)**
- Navegador dentro do app (opção A), no lugar de controlar o Chrome por acessibilidade (opção B). A B foi testada e o Play Protect bloqueia a instalação no Brasil. A A abre mão dos logins do Chrome.
- Até 3 sites. Só fecha a aba pedida; na dúvida, avisa e não fecha.
- `entra na natura e procura perfume` faz tudo à vista: um dedo na tela digita o endereço, acha a busca do site, digita e rola. Também `toca em…`, `rola`, `sobe`, `volta`. Só dentro do Recorte, com botão Parar. Não digita em campo de senha nem toca em botão de pagar, confirmar ou apagar. Sem IA: segue comandos fixos.
- `abre pelo chrome o promptmotion`: sites conhecidos abrem pelo nome (prompt-motion.com entrou em 24/12/2026); no Chrome, nome desconhecido vira pesquisa.
- `ok assistente`: só com o Recorte na tela e ligado pela pessoa (permissão do microfone pedida nessa hora). Usa o reconhecimento de voz do Android, que pode mandar o áudio ao Google. Responde falando quando o pedido é falado. Com o app fechado, não escuta. Frases prontas, sem IA.
- `cria uma pasta clientes no drive`: usa um script (Google Apps Script) na conta da própria pessoa, que só cria pastas. O link e a chave ficam só no celular; o script aceita o primeiro celular que ligar. Código em `app/src/main/res/raw/ponte.txt`.
- `waze para Avenida Paulista`, `toca Djavan no spotify`, `procura pizzaria no maps`, `abre o perfil … no instagram`: abrem o app já no lugar certo, pelos links que cada app oferece. O Recorte não toca dentro deles.
- `abre o waze` abre outro app do celular: Drive, Chrome, Maps, Waze e Spotify pelo nome, e qualquer outro instalado. Quando o nome também é um site conhecido, `abre o app da natura` escolhe o app. O Recorte só abre; não lê nem mexe no que há neles.
- Fora por enquanto: WhatsApp, IA paga e Play Store.

**Limites do projeto**
- Permissões: `INTERNET` e `RECORD_AUDIO` (microfone, desde a 0.8). O build falha se aparecer outra.
- Android 11 ou mais novo (minSdk 30). Só endereços https.

**Etapas (uma aprovação em cada)**
1. Instalar, abrir, trocar e fechar sites; abrir o Drive. Aprovada em 24/12/2026, instalou no celular dele.
2. Print na galeria, pasta `Referencias`: o botão vai direto para a escolha de imagens (toca, ajusta os cantos, salva várias seguidas) e, na mesma barra, oferece a página inteira (sai em partes se for longa; até 30 telas); `print da tela` salva só o visível; microfone para falar o pedido (tela de voz do Android, sem permissão nova); pesquisa no Google por comando; abrir o Chrome, ou um site e uma pesquisa nele.
3. Referências por segmento: salvar o site da tela num segmento e abrir com `abre referências de pizzaria`.
4. Tela Prints: por site, com anotação em cada um, compartilhar (inclusive para o Drive) e apagar com confirmação.
5. Visual final, ícone e nome.

**Etapa 1: peças**
- `Comando.java`: texto para ações. Java puro, testado em `testes/Testes.java`.
- `Abas.java`: quais sites estão abertos e qual combina com o nome pedido. Java puro, testado.
- `TelaPrincipal.java`: abas, páginas e campo de comando.

**O que mais pode dar errado, e o esperado**
- Site cai em outro endereço: `fecha natura` ainda funciona pelo endereço pedido.
- Sem internet ou endereço errado: aviso com `Tentar de novo`.
- Botão do site que abre outro app: não abre, avisa.
- Página pesada que derruba o navegador interno: fecha só aquela aba e avisa.
- Girar a tela ou voltar depois: as abas continuam na lista.

