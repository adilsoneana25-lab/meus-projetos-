package br.com.vertice.recorte;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Entende o texto digitado. Java puro, sem Android, para poder ser testado sozinho. */
final class Comando {
    enum Tipo { ABRIR, MOSTRAR, FECHAR, PRINT, PESQUISAR }
    /** O que o print salva. ESCOLHER = a pessoa não disse, então o app pergunta. */
    enum Modo { ESCOLHER, IMAGEM, PAGINA, TELA }

    static final String TODOS = "*";

    final Tipo tipo;
    /** Nome ou endereço; null = o site que está na tela; "*" = todos. */
    final String alvo;
    /** Pediu "no chrome": abre no app do Chrome, não no Recorte. */
    final boolean noChrome;
    final Modo modo;

    Comando(Tipo tipo, String alvo) { this(tipo, alvo, false); }
    Comando(Tipo tipo, String alvo, boolean noChrome) { this(tipo, alvo, noChrome, Modo.ESCOLHER); }
    Comando(Tipo tipo, String alvo, boolean noChrome, Modo modo) { this.tipo = tipo; this.alvo = alvo; this.noChrome = noChrome; this.modo = modo; }

    @Override public String toString() { return tipo + ":" + alvo + (noChrome ? "@chrome" : "") + (modo == Modo.ESCOLHER ? "" : "#" + modo); }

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
    }
    private static final Set<String> IGNORAR = new HashSet<>(Arrays.asList(("o a os as do da dos das de no na em um uma uns umas "
            + "site sites pagina aba abas guia guias tela app aplicativo tira tire tirar pra para mim por favor esse essa este esta desse dessa "
            + "deste desta nesse nessa mesmo mesma atual ele ela dele dela depois agora pode me").split(" ")));

    private static void verbo(Tipo t, String palavras) { for (String p : palavras.split(" ")) VERBOS.put(p, t); }

    static String limpar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    /** Ditado: "loja ponto com ponto br" vira "loja.com.br". */
    static String falado(String s) { return s.replaceAll("(?i)\\s+ponto\\s+", "."); }

    static List<Comando> ler(String texto) {
        String t = texto.trim().replaceAll("[.!?]+$", "");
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
        boolean teveAlvo = false;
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
                    saida.add(new Comando(tipo, n, chrome));
                    teveAlvo = true;
                }
                nome.setLength(0);
                if ((fim || novo != null) && tipo != null && !teveAlvo) saida.add(new Comando(tipo, null));
                if ((fim || novo != null) && tipo == Tipo.PRINT)
                    for (int k = inicio; k < saida.size(); k++) saida.set(k, new Comando(tipo, saida.get(k).alvo, false, modo));
                if (novo != null) { tipo = novo; teveAlvo = false; inicio = saida.size(); modo = Modo.ESCOLHER; }
            } else if (tipo == Tipo.PRINT && p.matches("imagem|imagens|foto|figura")) { modo = Modo.IMAGEM;
            } else if (tipo == Tipo.PRINT && p.matches("pagina|inteira|inteiro|toda|todo|completa|completo")) { if (modo != Modo.TELA) modo = Modo.PAGINA;
            } else if (tipo == Tipo.PRINT && p.equals("tela")) { modo = Modo.TELA;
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

    static boolean ehChrome(String alvo) { return alvo != null && limpar(alvo).matches("(google )?chrome"); }

    static boolean ehDrive(String alvo) {
        return alvo != null && limpar(alvo).matches("(google )?drive|(https://)?drive\\.google\\.com/?");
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
