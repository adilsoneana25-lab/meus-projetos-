package br.com.vertice.recorte;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Entende o texto digitado. Java puro, sem Android, para poder ser testado sozinho. */
final class Comando {
    enum Tipo { ABRIR, MOSTRAR, FECHAR, PRINT, PESQUISAR,
        /** Estes o app faz à vista da pessoa, com o dedo na tela. */
        ENTRAR, PROCURAR, TOCAR, ROLAR, VOLTAR }
    /** O que o print salva. ESCOLHER = a pessoa não disse, então o app pergunta. */
    enum Modo { ESCOLHER, IMAGEM, PAGINA, TELA }

    static final String TODOS = "*";

    final Tipo tipo;
    /** Nome ou endereço; null = o site que está na tela; "*" = todos. */
    final String alvo;
    /** Pediu "no chrome": abre no app do Chrome, não no Recorte. */
    final boolean noChrome;
    final Modo modo;
    /** Disse "app": procura entre os apps do celular antes dos sites. */
    boolean app;

    Comando(Tipo tipo, String alvo) { this(tipo, alvo, false); }
    Comando(Tipo tipo, String alvo, boolean noChrome) { this(tipo, alvo, noChrome, Modo.ESCOLHER); }
    Comando(Tipo tipo, String alvo, boolean noChrome, Modo modo) { this.tipo = tipo; this.alvo = alvo; this.noChrome = noChrome; this.modo = modo; }

    @Override public String toString() { return tipo + ":" + alvo + (noChrome ? "@chrome" : "") + (app ? "@app" : "") + (modo == Modo.ESCOLHER ? "" : "#" + modo); }

    /** Pesquisa vale no começo ou depois de "e"/vírgula; o resto da frase é o assunto, mesmo com "e" no meio. */
    private static final Pattern PESQUISA = Pattern.compile(
            "(?iu)(^|,\\s*|\\s+e\\s+)(?:pesquis[ae]r?|procur[ae]r?|busc[a]r?|busque)\\s+(.+)$");
    private static final Pattern PRINT_NO_FIM = Pattern.compile("(?iu)(?:(?:\\s+e|,)\\s+(?:tir[ae]r?\\s+)?|\\s+tir[ae]r?\\s+)(?:um\\s+|o\\s+)?(print(?:\\s+(?:da|do|de)\\s+(?:imagem|foto|tela|site inteiro|p[áa]gina(?:\\s+(?:inteira|toda|completa))?))?)\\s*$");
    private static final Pattern CHROME_NO_FIM = Pattern.compile("(?iu)\\s+(?:no|pelo|dentro do)\\s+(?:google\\s+)?chrome\\s*$");

    private static final Map<String, Tipo> VERBOS = new HashMap<>();
    private static final Map<String, String> CONHECIDOS = new HashMap<>();
    static {
        verbo(Tipo.ABRIR, "abre abra abrir abri");
        verbo(Tipo.MOSTRAR, "mostra mostre mostrar troca troque trocar volta volte voltar vai");
        verbo(Tipo.FECHAR, "fecha feche fechar");
        verbo(Tipo.PRINT, "print prints printa printar printe captura capture capturar");
        CONHECIDOS.put("apple", "apple.com/br");
        CONHECIDOS.put("google", "google.com");
        CONHECIDOS.put("natura", "natura.com.br");
        CONHECIDOS.put("awwwards", "awwwards.com");
        CONHECIDOS.put("behance", "behance.net");
        CONHECIDOS.put("dribbble", "dribbble.com");
        CONHECIDOS.put("pinterest", "br.pinterest.com");
        CONHECIDOS.put("mobbin", "mobbin.com");
        for (String s : new String[]{"promptmotion", "prompt motion", "prompt-motion"}) CONHECIDOS.put(s, "prompt-motion.com");
    }
    private static final Set<String> IGNORAR = new HashSet<>(Arrays.asList(("o a os as do da dos das de no na em pelo pela um uma uns umas "
            + "site sites pagina aba abas guia guias tela app aplicativo tira tire tirar pra para mim por favor esse essa este esta desse dessa "
            + "deste desta nesse nessa mesmo mesma atual ele ela dele dela depois agora pode me").split(" ")));

    private static void verbo(Tipo t, String palavras) { for (String p : palavras.split(" ")) VERBOS.put(p, t); }

    static String limpar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    /** Ditado: "loja ponto com ponto br" vira "loja.com.br". */
    static String falado(String s) { return s.replaceAll("(?i)\\s+ponto\\s+", "."); }

    private static final Pattern NOVA_PARTE = Pattern.compile("(?iu)(?:\\s*,\\s*(?:e\\s+)?|\\s+e\\s+|\\s+)(?:depois\\s+|a[íi]\\s+)?(?=(entr[ae]r?|acess[ae]r?|to[cq]u?[ae]r?|cli[cq]u?[ae]r?|apert[ae]r?|rol[ae]r?|des[cç][ae]r?|sob[er]r?|sub[ai]r?|volt[ae]r?|"
            + "pesquis[ae]r?|procur[ae]r?|busc[a]r?|busque|abr[aei]r?|fech[ae]r?|mostr[ae]r?|tir[ae]r?|print)\\s|(?:print|volta|volte|rola|role|desce|sobe)$)");
    private static final Pattern NO_SITE = Pattern.compile("(?iu)\\s+(?:(?:dentro\\s+)?(?:n[oa]|do|da|nesse|neste|nessa|nesta)\\s+(?:mesm[oa]\\s+)?(?:site|p[áa]gina)|aqui)$");

    /** "abre pelo chrome o site X" e "abre o chrome e entra em X" valem como "abre X no chrome". */
    private static final Pattern CHROME_ANTES = Pattern.compile("(?iu)^(abr[aei]r?|entr[ae]r?|acess[ae]r?)\\s+(?:n?o|pelo)\\s+(?:google\\s+)?chrome\\s+(?:e\\s+(?:entr[ae]r?|acess[ae]r?|v[aá]i?)\\s+)?(?!e\\s|,)(.+?)(?=$|(?:\\s+e|,)\\s+(?:tir|print|fech|abr|pesquis|procur|mostr))");

    static List<Comando> ler(String texto) {
        String t = CHROME_ANTES.matcher(texto.trim().replaceAll("[.!?]+$", "")).replaceFirst("abre $2 no chrome");
        List<Comando> maos = lerMaos(t);
        return maos != null ? maos : lerSimples(t);
    }

    /** Pedidos que o app faz à vista: entra, procura no site, toca, rola e volta. null se não houver nenhum. */
    private static List<Comando> lerMaos(String t) {
        List<String> partes = new ArrayList<>();
        Matcher m = NOVA_PARTE.matcher(t);
        int de = 0;
        while (m.find()) {
            // Só separa em "e", vírgula ou "depois"; espaço puro é parte do nome ("como abrir loja").
            if (m.group().trim().isEmpty()) continue;
            partes.add(t.substring(de, m.start()));
            de = m.end();
        }
        partes.add(t.substring(de));
        List<Comando> saida = new ArrayList<>();
        boolean achou = false, noSite = false;
        for (int i = 0; i < partes.size(); i++) {
            String parte = partes.get(i).trim();
            String[] p = parte.split("\\s+", 2);
            String verbo = limpar(p[0]), resto = p.length > 1 ? p[1].trim() : "", r = limpar(resto);
            if (verbo.matches("entr[ae]r?|acess[ae]r?")) {
                for (Comando c : lerSites("abre " + resto)) {
                    Comando n = new Comando(Tipo.ENTRAR, c.alvo, c.noChrome);
                    n.app = c.app;
                    saida.add(n);
                }
                achou = noSite = true;
            } else if (verbo.matches("pesquis[ae]r?|procur[ae]r?|busc[a]r?|busque")) {
                Matcher s = NO_SITE.matcher(resto);
                if (!noSite && !s.find()) { // pesquisa comum, no Google: o assunto vai até o fim, a não ser que venha um pedido novo
                    StringBuilder tudo = new StringBuilder(parte);
                    while (i + 1 < partes.size() && !limpar(partes.get(i + 1)).matches("(entr[ae]r?|acess[ae]r?|to[cq]u?[ae]r?|cli[cq]u?[ae]r?|apert[ae]r?|rol[ae]r?|tir[ae]r?|print)\\b.*"))
                        tudo.append(" e ").append(partes.get(++i));
                    saida.addAll(lerSimples(tudo.toString()));
                    continue;
                }
                String assunto = NO_SITE.matcher(resto).replaceFirst("").replaceFirst("(?iu)^(?:por|pel[oa]|sobre)\\s+", "").trim();
                saida.add(new Comando(Tipo.PROCURAR, assunto.isEmpty() ? null : assunto));
                achou = noSite = true;
            } else if (verbo.matches("to[cq]u?[ae]r?|cli[cq]u?[ae]r?|apert[ae]r?")) {
                String alvo = resto.replaceFirst("(?iu)^(?:em|n[oa]s?|o|a)\\s+", "").replaceFirst("(?iu)^(?:bot[ãa]o|link|aba)\\s+(?:(?:de|do|da)\\s+)?", "").trim();
                saida.add(new Comando(Tipo.TOCAR, alvo.isEmpty() ? null : alvo));
                achou = true;
            } else if (verbo.matches("rol[ae]r?|desc?[ae]r?|sob[er]|sub[ai]r?") || verbo.matches("volt[ae]r?") && r.matches(".*\\b(topo|comeco|inicio)\\b.*")) {
                boolean cima = verbo.matches("sob[er]|sub[ai]r?|volt[ae]r?") || r.matches(".*\\bcima\\b.*");
                saida.add(new Comando(Tipo.ROLAR, r.matches(".*\\b(topo|comeco|inicio)\\b.*") ? "topo" : cima ? "cima" : r.matches(".*\\b(fim|final|tudo|toda)\\b.*") ? "fim" : null));
                achou = true;
            } else if (verbo.matches("volt[ae]r?") && r.matches("|(a |uma |para a |pra |para )?(pagina|tras)( anterior)?|atras")) {
                saida.add(new Comando(Tipo.VOLTAR, null));
                achou = true;
            } else saida.addAll(lerSites(parte));
        }
        return achou ? saida : null;
    }

    private static List<Comando> lerSimples(String t) {
        Matcher m = PESQUISA.matcher(t);
        if (!m.find()) return lerSites(t);
        List<Comando> saida = lerSites(t.substring(0, m.start()));
        String assunto = m.group(2);
        Matcher print = PRINT_NO_FIM.matcher(assunto);
        List<Comando> fotos = print.find() ? lerSites(print.group(1)) : new ArrayList<>();
        assunto = PRINT_NO_FIM.matcher(assunto).replaceFirst("");
        boolean chrome = CHROME_NO_FIM.matcher(assunto).find();
        assunto = CHROME_NO_FIM.matcher(assunto).replaceFirst("")
                .replaceFirst("(?iu)^(?:no google\\s+)?(?:por|sobre)\\s+|^no google\\s+", "").trim();
        saida.add(new Comando(Tipo.PESQUISAR, assunto.isEmpty() ? null : assunto, chrome));
        saida.addAll(fotos);
        return saida;
    }

    static String pesquisa(String assunto) {
        return "https://www.google.com/search?hl=pt-BR&q=" + URLEncoder.encode(assunto, StandardCharsets.UTF_8);
    }
    static boolean ehPesquisa(String url) { return url.matches("https://(www\\.)?google\\.com(\\.br)?/search\\?.*"); }

    private static List<Comando> lerSites(String texto) {
        List<Comando> saida = new ArrayList<>();
        Tipo tipo = null;
        boolean teveAlvo = false, app = false;
        int inicio = 0;
        Modo modo = Modo.ESCOLHER;
        StringBuilder nome = new StringBuilder();
        String[] palavras = falado(texto).replace(",", " , ").replace(";", " , ").trim().split("\\s+");
        for (int i = 0; i <= palavras.length; i++) {
            boolean fim = i == palavras.length;
            String crua = fim ? "" : palavras[i].replaceAll("[.!?:]+$", "");
            String p = limpar(crua);
            Tipo novo = VERBOS.get(p);
            if (fim || novo != null || p.equals("e") || p.equals(",")) {
                if (tipo != null && nome.length() > 0) {
                    String n = nome.toString();
                    boolean chrome = tipo == Tipo.ABRIR && n.endsWith(" chrome") && !ehChrome(n);
                    if (chrome) { // "abre apple e natura no chrome": vale para os dois
                        n = n.substring(0, n.length() - 7);
                        for (int k = saida.size() - 1; k >= inicio; k--) saida.set(k, new Comando(tipo, saida.get(k).alvo, true));
                    }
                    Comando c = new Comando(tipo, n, chrome);
                    c.app = app && tipo == Tipo.ABRIR && !chrome;
                    saida.add(c);
                    teveAlvo = true;
                }
                nome.setLength(0);
                app = false;
                if ((fim || novo != null) && tipo != null && !teveAlvo) saida.add(new Comando(tipo, null));
                if ((fim || novo != null) && tipo == Tipo.PRINT)
                    for (int k = inicio; k < saida.size(); k++) saida.set(k, new Comando(tipo, saida.get(k).alvo, false, modo));
                if (novo != null) { tipo = novo; teveAlvo = false; inicio = saida.size(); modo = Modo.ESCOLHER; }
            } else if (tipo == Tipo.PRINT && p.matches("imagem|imagens|foto|figura")) { modo = Modo.IMAGEM;
            } else if (tipo == Tipo.PRINT && p.matches("pagina|inteira|inteiro|toda|todo|completa|completo")) { if (modo != Modo.TELA) modo = Modo.PAGINA;
            } else if (tipo == Tipo.PRINT && p.equals("tela")) { modo = Modo.TELA;
            } else if (p.matches("app|apps|aplicativo")) { app = true;
            } else if (tipo != null && p.matches("tudo|todos|todas")) {
                nome.setLength(0);
                nome.append(TODOS);
            } else if (tipo != null && !p.isEmpty() && !IGNORAR.contains(p) && !nome.toString().equals(TODOS)) {
                if (nome.length() > 0) nome.append(' ');
                nome.append(crua.contains(".") ? crua : p);
            }
        }
        return saida;
    }

    static boolean ehChrome(String alvo) { return CHROME.equals(pacote(alvo)); }

    static final String CHROME = "com.android.chrome";

    /** Apps que abrem pelo nome sem dizer "app", com os jeitos que o ditado costuma escrever. null = não é um deles. */
    static String pacote(String alvo) {
        if (alvo == null) return null;
        String a = limpar(alvo);
        if (a.matches("(google )?chrome")) return CHROME;
        if (a.matches("(google )?drive|(https://)?drive\\.google\\.com/?")) return "com.google.android.apps.docs";
        if (a.matches("(google )?(maps?|mapas?)")) return "com.google.android.apps.maps";
        if (a.matches("waze|waise|waize|uaze|weize|ueize")) return "com.waze";
        if (a.matches("e?spotify|spotfy|spotifi|e?spotifai")) return "com.spotify.music";
        return null;
    }

    /** Posições dos apps com esse nome, do mais certo para o menos: igual, contém as palavras, está contido, quase igual (erro de digitação). */
    static List<Integer> acharApp(String alvo, List<String> nomes) {
        String a = limpar(alvo);
        if (a.equals("insta")) a = "instagram";
        else if (a.matches("face")) a = "facebook";
        else if (a.matches("zap|zap ?zap|whats|wpp")) a = "whatsapp";
        else if (a.matches("(ead )?(minha )?faculdade|(ead )?unifate[a-z]*( ead)?")) a = "unifatecie";
        List<List<Integer>> grupos = new ArrayList<>();
        for (int i = 0; i < 4; i++) grupos.add(new ArrayList<>());
        if (a.length() < 2) return grupos.get(0);
        String aj = a.replace(" ", "");
        for (int i = 0; i < nomes.size(); i++) {
            String n = limpar(nomes.get(i)), nj = n.replace(" ", "");
            if (nj.equals(aj)) grupos.get(0).add(i);
            else if ((" " + n + " ").contains(" " + a + " ")) grupos.get(1).add(i);
            else if (n.length() >= 4 && (" " + a + " ").contains(" " + n + " ")) grupos.get(2).add(i);
            else {
                boolean quase = parecido(aj, nj);
                for (String p : n.split("[^a-z0-9]+")) quase |= parecido(aj, p);
                if (quase) grupos.get(3).add(i);
            }
        }
        for (List<Integer> g : grupos) if (!g.isEmpty()) return g;
        return grupos.get(0);
    }

    /** Até 1 letra errada em nomes de 5 letras, 2 a partir de 9. */
    private static boolean parecido(String a, String b) {
        int limite = Math.min(a.length(), b.length()) >= 9 ? 2 : Math.min(a.length(), b.length()) >= 5 ? 1 : 0;
        if (limite == 0 || Math.abs(a.length() - b.length()) > limite) return false;
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int canto = d[0];
            d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int antes = d[j];
                d[j] = Math.min(Math.min(d[j], d[j - 1]) + 1, canto + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                canto = antes;
            }
        }
        return d[b.length()] <= limite;
    }

    /** Nome ou endereço vira https://... ; null se não souber. Só aceita sites da web. */
    static String endereco(String alvo) {
        if (alvo == null) return null;
        String s = CONHECIDOS.getOrDefault(limpar(alvo), alvo).trim().replaceFirst("(?i)^https?://", "");
        return dominio(s) == null ? null : "https://" + s;
    }

    /** "https://www.Apple.com/br/" -> "apple.com"; null se não for endereço. */
    static String dominio(String url) {
        if (url == null) return null;
        String s = url.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "");
        s = s.split("[/?#]", 2)[0].replaceFirst(":\\d+$", "").replaceFirst("^(www|m)\\.", "");
        return s.matches("[\\p{L}0-9-]+(\\.[\\p{L}0-9-]+)+") ? s : null;
    }
}
