package br.com.vertice.testechrome;

import java.text.Normalizer;
import java.util.*;

/** Entende o texto digitado. Java puro, sem Android, para poder ser testado sozinho. */
final class Comando {
    enum Tipo { ABRIR, PRINT, FECHAR }

    final Tipo tipo;
    /** Endereço (apple.com/br) ou nome de site; null = o site que está na tela. */
    final String alvo;

    Comando(Tipo tipo, String alvo) { this.tipo = tipo; this.alvo = alvo; }

    @Override public String toString() { return tipo + ":" + alvo; }

    private static final Set<String> ABRIR = conj("abre abra abrir abri");
    private static final Set<String> PRINT = conj("print prints printa printar printe captura capture capturar");
    private static final Set<String> FECHAR = conj("fecha feche fechar");
    private static final Set<String> IGNORAR = conj("o a os as do da dos das de no na em um uma uns umas site sites pagina "
            + "aba abas guia guias tela tira tire tirar pra para mim por favor esse essa este esta desse dessa deste desta "
            + "nesse nessa mesmo mesma atual ele ela dele dela depois agora pode me chrome");

    private static final Map<String, String> CONHECIDOS = new HashMap<>();
    static {
        CONHECIDOS.put("apple", "apple.com/br");
        CONHECIDOS.put("natura", "natura.com.br");
        CONHECIDOS.put("awwwards", "awwwards.com");
        CONHECIDOS.put("behance", "behance.net");
        CONHECIDOS.put("dribbble", "dribbble.com");
        CONHECIDOS.put("pinterest", "br.pinterest.com");
        CONHECIDOS.put("mobbin", "mobbin.com");
    }

    private static Set<String> conj(String s) { return new HashSet<>(Arrays.asList(s.split(" "))); }

    static String limpar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    static List<Comando> ler(String texto) {
        List<Comando> saida = new ArrayList<>();
        Tipo tipo = null;
        boolean teveAlvo = false;
        StringBuilder nome = new StringBuilder();
        String[] palavras = texto.replace(",", " , ").replace(";", " , ").trim().split("\\s+");
        for (int i = 0; i <= palavras.length; i++) {
            String crua = i < palavras.length ? palavras[i].replaceAll("[.!?:]+$", "") : "";
            String p = limpar(crua);
            Tipo novo = ABRIR.contains(p) ? Tipo.ABRIR : PRINT.contains(p) ? Tipo.PRINT : FECHAR.contains(p) ? Tipo.FECHAR : null;
            boolean fim = i == palavras.length;
            if (fim || novo != null || p.equals("e") || p.equals(",")) {
                if (tipo != null && nome.length() > 0) {
                    saida.add(new Comando(tipo, nome.toString()));
                    teveAlvo = true;
                }
                nome.setLength(0);
                if ((fim || novo != null) && tipo != null && !teveAlvo) saida.add(new Comando(tipo, null));
                if (novo != null) { tipo = novo; teveAlvo = false; }
            } else if (tipo != null && !p.isEmpty() && !IGNORAR.contains(p)) {
                if (nome.length() > 0) nome.append(' ');
                nome.append(crua.contains(".") ? crua : p);
            }
        }
        return saida;
    }

    /** Transforma nome ou endereço em https://... ; null se não souber. Só aceita sites da web. */
    static String endereco(String alvo) {
        if (alvo == null) return null;
        String s = CONHECIDOS.getOrDefault(limpar(alvo), alvo).replaceFirst("(?i)^https?://", "");
        if (dominio(s) == null) return null;
        return "https://" + s;
    }

    /** "https://www.Apple.com/br/" -> "apple.com"; null se não for endereço. */
    static String dominio(String url) {
        if (url == null) return null;
        String s = url.trim().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "");
        s = s.split("[/?#]", 2)[0].replaceFirst(":\\d+$", "").replaceFirst("^(www|m)\\.", "");
        return s.matches("[\\p{L}0-9-]+(\\.[\\p{L}0-9-]+)+") ? s : null;
    }

    /** Mesmo domínio, ou um dentro do outro (loja.natura.com.br e natura.com.br). */
    static boolean mesmoSite(String a, String b) {
        if (a == null || b == null) return false;
        return a.equals(b) || a.endsWith("." + b) || b.endsWith("." + a);
    }
}
