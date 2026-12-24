package br.com.vertice.recorte;

import java.util.*;

public class Testes {
    static int falhas = 0;
    static void igual(Object obtido, Object esperado) {
        boolean ok = String.valueOf(obtido).equals(String.valueOf(esperado));
        if (!ok) falhas++;
        System.out.println((ok ? "ok    " : "FALHA ") + obtido + (ok ? "" : "  esperado " + esperado));
    }
    static String nomes(java.util.List<Abas.Aba> l) { StringBuilder b = new StringBuilder(); for (Abas.Aba a : l) b.append(a.nome()).append(' '); return b.toString().trim(); }

    public static void main(String[] x) {
        igual(Comando.ler("Abre o site da Apple e o da Natura"), "[ABRIR:apple, ABRIR:natura]");
        igual(Comando.ler("abre apple.com.br, natura.com.br e awwwards"), "[ABRIR:apple.com.br, ABRIR:natura.com.br, ABRIR:awwwards]");
        igual(Comando.ler("Fecha a Natura."), "[FECHAR:natura]");
        igual(Comando.ler("feche o mesmo site"), "[FECHAR:null]");
        igual(Comando.ler("fecha todos os sites"), "[FECHAR:*]");
        igual(Comando.ler("volta para a apple e fecha a natura"), "[MOSTRAR:apple, FECHAR:natura]");
        igual(Comando.ler("tira print da natura"), "[PRINT:natura]");
        igual(Comando.ler("Abre loja ponto com ponto br e tira print"), "[ABRIR:loja.com.br, PRINT:null]");
        igual(Comando.ler("abre o Chrome"), "[ABRIR:chrome]");
        igual(Comando.ler("abre a natura no chrome"), "[ABRIR:natura@chrome]");
        igual(Comando.ler("abre apple e natura no Chrome"), "[ABRIR:apple@chrome, ABRIR:natura@chrome]");
        igual(Comando.ler("fecha apple e abre natura no chrome"), "[FECHAR:apple, ABRIR:natura@chrome]");
        igual(Comando.ler("Pesquisa pizzarias em São Paulo"), "[PESQUISAR:pizzarias em São Paulo]");
        igual(Comando.ler("pesquise no google por como abre uma empresa?"), "[PESQUISAR:como abre uma empresa]");
        igual(Comando.ler("procura móveis e decoração no chrome"), "[PESQUISAR:móveis e decoração@chrome]");
        igual(Comando.ler("abre natura e pesquisa perfumes, cremes e tira print"), "[ABRIR:natura, PESQUISAR:perfumes, cremes, PRINT:null]");
        igual(Comando.ler("pesquisa blusa print"), "[PESQUISAR:blusa print]");
        igual(Comando.ler("pesquisa blusa e print"), "[PESQUISAR:blusa, PRINT:null]");
        igual(Comando.ler("pesquisa blusa tira print"), "[PESQUISAR:blusa, PRINT:null]");
        igual(Comando.ler("pesquisa"), "[]");
        igual(new Abas.Aba(Comando.pesquisa("São Paulo & cia")).nome(), "São Paulo & cia");
        igual(Comando.ehPesquisa("https://naogoogle.com/search?q=x"), false);
        igual(Comando.ler("tira print da imagem da natura"), "[PRINT:natura#IMAGEM]");
        igual(Comando.ler("print da página inteira da apple"), "[PRINT:apple#PAGINA]");
        igual(Comando.ler("print do site inteiro"), "[PRINT:null#PAGINA]");
        igual(Comando.ler("abre natura e tira print da tela toda"), "[ABRIR:natura, PRINT:null#TELA]");
        igual(Comando.ler("print da imagem e fecha a página"), "[PRINT:null#IMAGEM, FECHAR:null]");
        igual(Comando.ler("pesquisa bolos e tira print da página inteira"), "[PESQUISAR:bolos, PRINT:null#PAGINA]");
        igual(Comando.ler("pesquisa imagem de bolo"), "[PESQUISAR:imagem de bolo]");
        igual(Comando.ler("entra na natura e procura perfume"), "[ENTRAR:natura, PROCURAR:perfume]");
        igual(Comando.ler("Entra no site da Apple, procura por iPhone e tira print da página inteira"), "[ENTRAR:apple, PROCURAR:iPhone, PRINT:null#PAGINA]");
        igual(Comando.ler("entra em pt.wikipedia.org e procura pão de queijo e café"), "[ENTRAR:pt.wikipedia.org, PROCURAR:pão de queijo e café]");
        igual(Comando.ler("entra no waze"), "[ENTRAR:waze]");
        igual(Comando.ler("entra na natura"), "[ENTRAR:natura]");
        igual(Comando.ler("procura batom no site"), "[PROCURAR:batom]");
        igual(Comando.ler("procura batom nesse site e rola"), "[PROCURAR:batom, ROLAR:null]");
        igual(Comando.ler("procura batom e base"), "[PESQUISAR:batom e base]");
        igual(Comando.ler("pesquisa passagem de ida e volta para o Rio"), "[PESQUISAR:passagem de ida e volta para o Rio]");
        igual(Comando.ler("pesquisa como entrar na natura"), "[PESQUISAR:como entrar na natura]");
        igual(Comando.ler("toca no botão Saiba mais"), "[TOCAR:Saiba mais]");
        igual(Comando.ler("clica em Preços e planos e depois rola até o fim"), "[TOCAR:Preços e planos, ROLAR:fim]");
        igual(Comando.ler("rola para cima"), "[ROLAR:cima]");
        igual(Comando.ler("desce a página"), "[ROLAR:null]");
        igual(Comando.ler("sobe até o topo"), "[ROLAR:topo]");
        igual(Comando.ler("volta ao topo"), "[ROLAR:topo]");
        igual(Comando.ler("volta"), "[VOLTAR:null]");
        igual(Comando.ler("volta a página"), "[VOLTAR:null]");
        igual(Comando.ler("volta pra natura"), "[MOSTRAR:natura]");
        for (String s : new String[]{"promptmotion", "Prompt Motion", "prompt-motion", "prompt-motion.com"}) igual(Comando.endereco(s), "https://prompt-motion.com");
        igual(Comando.ler("abre o site do promptmotion no chrome"), "[ABRIR:promptmotion@chrome]");
        igual(Comando.ler("abre o prompt motion pelo Chrome"), "[ABRIR:prompt motion@chrome]");
        igual(Comando.ler("abrir pelo chrome o site do promptmotion"), "[ABRIR:promptmotion@chrome]");
        igual(Comando.ler("abre no chrome a natura e a apple"), "[ABRIR:natura@chrome, ABRIR:apple@chrome]");
        igual(Comando.ler("abre o chrome e entra no promptmotion"), "[ABRIR:promptmotion@chrome]");
        igual(Comando.ler("abre o chrome no site do promptmotion"), "[ABRIR:promptmotion@chrome]");
        igual(Comando.ler("abre o chrome e o waze"), "[ABRIR:chrome, ABRIR:waze]");
        igual(Comando.ler("abre no chrome a natura e fecha apple"), "[ABRIR:natura@chrome, FECHAR:apple]");
        String[][] lugares = {
            {"waze para Avenida Paulista 1000", "WAZE ROTA Avenida Paulista 1000", "https://waze.com/ul?q=Avenida%20Paulista%201000&navigate=yes"},
            {"abre o waze para casa", "WAZE ROTA casa", "https://waze.com/ul?favorite=home&navigate=yes"},
            {"abre o waze e vai pro trabalho", "WAZE ROTA trabalho", "https://waze.com/ul?favorite=work&navigate=yes"},
            {"me leva para o Parque Ibirapuera", "WAZE ROTA o Parque Ibirapuera", null},
            {"me leva pra Rua Augusta pelo maps", "MAPS ROTA Rua Augusta", "https://www.google.com/maps/dir/?api=1&destination=Rua%20Augusta"},
            {"vai para Santos no waze", "WAZE ROTA Santos", null},
            {"procura pizzaria no maps", "MAPS BUSCA pizzaria", null},
            {"toca Djavan no Spotify", "SPOTIFY BUSCA Djavan", "spotify:search:Djavan"},
            {"abre o spotify e procura Racionais", "SPOTIFY BUSCA Racionais", null},
            {"procura site de barbearia no youtube", "YOUTUBE BUSCA site de barbearia", null},
            {"abre o perfil @vertice.digital.sp no instagram", "INSTAGRAM PERFIL @vertice.digital.sp", "https://www.instagram.com/vertice.digital.sp/"},
            {"abre o perfil da natura no insta", "INSTAGRAM PERFIL natura", null},
            {"procura barbearia no tik tok", "TIKTOK BUSCA barbearia", "https://www.tiktok.com/search?q=barbearia"},
        };
        for (String[] l : lugares) { igual(Lugar.ler(l[0]), l[1]); if (l[2] != null) igual(Lugar.ler(l[0]).link(), l[2]); }
        for (String s : new String[]{"abre o waze", "abre maps, waze e o spotify", "abre apple e natura", "entra na natura e procura perfume", "pesquisa mapa de sao paulo", "toca em Comprar", "procura batom no site", "volta pra natura", "abre o instagram", "vai pra apple", "vai para a natura"})
            igual(Lugar.ler(s), null);
        List<String> meus = Arrays.asList("TikTok", "EaD Unifatecie", "Daxus", "Claude", "Claude Duet", "Facebook", "Instagram", "WhatsApp");
        String[][] pedidos = {{"tiktok", "[0]"}, {"tik tok", "[0]"}, {"unifaticie", "[1]"}, {"ead unifaticie", "[1]"}, {"faculdade", "[1]"}, {"daxus", "[2]"}, {"daxos", "[2]"},
            {"claude", "[3]"}, {"claude duet", "[4]"}, {"face", "[5]"}, {"insta", "[6]"}, {"zap", "[7]"}, {"banco", "[]"}};
        for (String[] q : pedidos) igual(Comando.acharApp(q[0], meus), q[1]);
        igual(Assistente.depoisDoNome("OK assistente"), "");
        igual(Assistente.depoisDoNome("ok, assistente, abre a natura"), "abre a natura");
        igual(Assistente.depoisDoNome("Okay assistente abre o waze"), "abre o waze");
        igual(Assistente.depoisDoNome("eu tenho uma assistente social"), null);
        igual(Assistente.depoisDoNome("ta bom ok assistente que horas são"), "que horas são");
        for (String s : new String[]{"para", "Parar.", "pode parar", "chega"}) igual(Assistente.ehParar(s), true);
        igual(Assistente.ehParar("para a natura"), false);
        igual(Assistente.ehDesligar("desliga o assistente"), true);
        igual(Assistente.ehLigar("liga o ok assistente"), true);
        Calendar q = new GregorianCalendar(2026, 11, 24, 15, 5);
        igual(Assistente.responder("que horas são?", q), "São 15 horas e 5 minutos.");
        igual(Assistente.responder("que dia é hoje", q), "Hoje é quinta-feira, 24 de dezembro.");
        igual(Assistente.responder("obrigado", q), "De nada!");
        for (String s : new String[]{"abre a natura", "pesquisa que dia é o carnaval", "oi abre a apple", "pesquisa que horas são em Lisboa"}) igual(Assistente.responder(s, q), null);
        igual(Assistente.responder("bom dia", q), "Boa tarde! O que você quer abrir?");
        igual(Assistente.anunciar(Comando.ler("entra na natura e procura perfume e tira print")), "Entrando em natura e procurando perfume.");
        igual(Assistente.anunciar(Lugar.ler("waze para casa")), "Abrindo o caminho para casa.");
        String[][] pastas = {{"cria uma pasta clientes no drive", "Clientes em null"}, {"criar pasta de fotos no Google Drive", "Fotos em null"}, {"cria no drive uma pasta chamada Notas 2026", "Notas 2026 em null"},
            {"cria uma pasta no drive com o nome de orçamentos.", "Orçamentos em null"}, {"cria uma pasta pizzaria dentro de meus projetos", "Pizzaria em Meus projetos"}, {"cria uma pasta nova chamada bolos dentro da pasta sites no drive", "Bolos em Sites"},
            {"faz uma pasta teste na pasta clientes", "Teste em Clientes"}, {"cria uma pasta no drive", "null em null"}, {"abre uma pasta nova no drive chamada aulas", "Aulas em null"}, {"cria uma pasta para a faculdade", "Faculdade em null"},
            {"abre a pasta clientes", "null"}, {"abre o drive", "null"}, {"pesquisa como criar pasta no drive", "null"}};
        for (String[] p : pastas) igual(Pasta.ler(p[0]), p[1]);
        igual(Pasta.link("veja https://script.google.com/macros/s/AKfycbx_aaaaaaaaaaaaaaaaaaaa-1/exec ok"), "https://script.google.com/macros/s/AKfycbx_aaaaaaaaaaaaaaaaaaaa-1/exec");
        igual(Pasta.link("https://script.google.com.golpe.com/macros/s/AKfycbx_aaaaaaaaaaaaaaaaaaaa/exec"), null);
        igual(Pasta.link("https://script.google.com/d/abc/edit"), null);
        igual(Comando.ler("tira um print"), "[PRINT:null]");
        igual(Comando.ler("abre grão café"), "[ABRIR:grao cafe]");
        igual(Comando.ler("bom dia"), "[]");
        igual(Comando.ler("Abre o app Google Drive"), "[ABRIR:google drive@app]");
        for (String s : new String[]{"drive", "Google Drive", "drive.google.com"}) igual(Comando.pacote(s), "com.google.android.apps.docs");
        igual(Comando.pacote("testdrive.com"), null);
        for (String s : new String[]{"maps", "Google Maps", "mapa"}) igual(Comando.pacote(s), "com.google.android.apps.maps");
        igual(Comando.pacote("Waze"), "com.waze");
        igual(Comando.pacote("Spotify"), "com.spotify.music");
        igual(Comando.pacote("waze.com"), null);
        igual(Comando.ler("abre maps, waze e o spotify"), "[ABRIR:maps, ABRIR:waze, ABRIR:spotify]");
        igual(Comando.ler("abre o app da natura e apple"), "[ABRIR:natura@app, ABRIR:apple]");
        List<String> apps = Arrays.asList("Calculadora", "Google Agenda", "Agenda", "Mi Vídeo", "Mi Música", "Nubank");
        igual(Comando.acharApp("agenda", apps), "[2]");
        igual(Comando.acharApp("video", apps), "[3]");
        igual(Comando.acharApp("mi", apps), "[3, 4]");
        igual(Comando.acharApp("nu", apps), "[]");
        igual(Comando.endereco("Apple"), "https://apple.com/br");
        igual(Comando.endereco("http://exemplo.com/a?b=1"), "https://exemplo.com/a?b=1");
        igual(Comando.endereco("grao cafe"), null);
        igual(Comando.endereco("javascript:alert(1)"), null);
        igual(Comando.endereco("file:///sdcard/x.html"), null);

        Abas a = new Abas();
        Abas.Aba natura = new Abas.Aba("https://natura.com.br"), apple = new Abas.Aba("https://apple.com/br"), grao = new Abas.Aba("https://www.grao-cafe.com.br/loja");
        a.abrir(natura); a.abrir(apple); a.abrir(grao);
        igual(a.cheia(), true);
        igual(nomes(a.achar("natura")), "natura");
        igual(nomes(a.achar("grão café")), "grao-cafe");
        igual(nomes(a.achar("minhanatura.com.br")), "");
        natura.url = "https://outrodominio.com/x";
        igual(nomes(a.achar("natura")), "outrodominio");
        natura.url = "https://apple.com/br/iphone";
        igual(a.achar("apple").size(), 2);
        a.fechar(grao);
        igual(a.atual == apple, true);
        a.fechar(natura);
        igual(a.atual == apple, true);
        a.fechar(apple);
        igual(a.atual, null);
        igual(new Abas.Aba("https://loja.natura.com.br").nome(), "natura");
        igual(new Abas.Aba("https://br.pinterest.com").nome(), "pinterest");
        if (falhas > 0) { System.out.println(falhas + " falha(s)"); System.exit(1); }
    }
}
