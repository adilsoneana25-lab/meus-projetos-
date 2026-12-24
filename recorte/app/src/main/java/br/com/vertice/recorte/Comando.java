package br.com.vertice.recorte;

import java.text.Normalizer;
import java.util.*;

/** Entende o texto digitado. Java puro, sem Android, para poder ser testado sozinho. */
final class Comando {
    enum Tipo { ABRIR, MOSTRAR, FECHAR, PRINT }

    static final String TODOS = "*";

    final Tipo tipo;
    /** Nome ou endereço; null = o site que está na tela; "*" = todos. */
    final String alvo;

    Comando(Tipo tipo, String alvo) { this.tipo = tipo; this.alvo = alvo; }

    @Override public String toString() { return tipo + ":" + alvo; }

    private static final Map<String, Tipo> VERBOS = new HashMap<>();
    private static final Map<String, String> CONHECIDOS = new HashMap<>();
    static {
        verbo(Tipo.ABRIR, "abre abra abrir abri");
        verbo(Tipo.MOSTRAR, "mostra mostre mostrar troca troque trocar volta volte voltar vai");
        verbo(Tipo.FECHAR, "fecha feche fechar");
        verbo(Tipo.PRINT, "print prints printa printar printe captura capture capturar");
        CONHECIDOS.put("apple", "apple.com/br");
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
        List<Comando> saida = new ArrayList<>();
        Tipo tipo = null;
        boolean teveAlvo = false;
        StringBuilder nome = new StringBuilder();
        String[] palavras = falado(texto).replace(",", " , ").replace(";", " , ").trim().split("\\s+");
        for (int i = 0; i <= palavras.length; i++) {
            boolean fim = i == palavras.length;
            String crua = fim ? "" : palavras[i].replaceAll("[.!?:]+$", "");
            String p = limpar(crua);
            Tipo novo = VERBOS.get(p);
            if (fim || novo != null || p.equals("e") || p.equals(",")) {
                if (tipo != null && nome.length() > 0) {
                    saida.add(new Comando(tipo, nome.toString()));
                    teveAlvo = true;
                }
                nome.setLength(0);
                if ((fim || novo != null) && tipo != null && !teveAlvo) saida.add(new Comando(tipo, null));
                if (novo != null) { tipo = novo; teveAlvo = false; }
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
