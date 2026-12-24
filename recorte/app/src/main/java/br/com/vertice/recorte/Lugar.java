package br.com.vertice.recorte;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Abre outro app já no lugar certo, pelo link que o próprio app oferece. Java puro, para poder ser testado sozinho. */
final class Lugar {
    enum App {
        WAZE("Waze", "com.waze"), MAPS("Maps", "com.google.android.apps.maps"), SPOTIFY("Spotify", "com.spotify.music"),
        YOUTUBE("YouTube", "com.google.android.youtube"), INSTAGRAM("Instagram", "com.instagram.android"), TIKTOK("TikTok", "com.zhiliaoapp.musically");
        final String nome, pacote;
        App(String nome, String pacote) { this.nome = nome; this.pacote = pacote; }
    }
    enum Acao { BUSCA, ROTA, PERFIL }

    final App app;
    final Acao acao;
    final String alvo;
    private Lugar(App app, Acao acao, String alvo) { this.app = app; this.acao = acao; this.alvo = alvo.trim(); }
    @Override public String toString() { return app + " " + acao + " " + alvo; }

    private static final String MAPA = "waze|waise|waize|uaze|google maps|google mapas|maps|mapas|mapa";
    private static final String APPS = MAPA + "|e?spotify|spotfy|spotifi|youtube|yutube|instagram|insta|tik ?tok|tic ?toc";
    private static final String ABRE = "(?:abr[aei]r?|entr[ae]r?)";
    private static final String BUSCAR = "(?:pesquis[ae]r?|procur[ae]r?|busca|buscar|busque|to[cq]u?[ae]r?|colo[cq]u?[ae]r?|p[oõ]e|bota)";
    private static final String PRA = "(?:para|pra|pro|at[eé])";
    private static Pattern p(String s) { return Pattern.compile("(?iu)^" + s + "$"); }

    private static final Pattern
            BUSCA_NO_APP = p(BUSCAR + "\\s+(.+?)\\s+(?:n[oa]|pelo|dentro do)\\s+(?:app\\s+(?:do\\s+)?)?(" + APPS + ")"),
            APP_E_BUSCA = p(ABRE + "\\s+(?:o\\s+)?(" + APPS + ")\\s*(?:e|,)\\s*" + BUSCAR + "\\s+(.+)"),
            APP_PARA = p("(?:" + ABRE + "\\s+)?(?:o\\s+)?(" + MAPA + ")\\s*(?:(?:e|,)\\s*)?(?:(?:v[aá]i?|ir|me leva|rota|tra[cç]a a rota)\\s+)?" + PRA + "\\s+(.+)"),
            ROTA = p("(?:me leva|me leve|rota|como chegar|como chego|(?:ir|vai)(?=.*\\s(?:n[oa]|pelo|com o)\\s+(?:" + MAPA + ")$))\\s+(?:" + PRA + "|em|n[oa]|ao?)\\s+(.+?)(?:\\s+(?:n[oa]|pelo|com o)\\s+(" + MAPA + "))?"),
            PERFIL = p(ABRE + "\\s+(?:o\\s+)?(?:perfil|p[aá]gina|conta)\\s+(?:(?:d[oae]|da)\\s+)?(@?.+?)\\s+(?:n[oa]|do)\\s+(instagram|insta|tik ?tok|tic ?toc|youtube)"),
            APP_E_PERFIL = p(ABRE + "\\s+(?:o\\s+)?(instagram|insta|tik ?tok|tic ?toc|youtube)\\s+(?:(?:e\\s+(?:entra|abre|vai)\\s+)?(?:n?o)\\s+perfil\\s+(?:d[oae]\\s+)?)(@?.+)");

    /** null = não é um pedido desse tipo. */
    static Lugar ler(String texto) {
        String t = texto.trim().replaceAll("[.!?]+$", "");
        Matcher m;
        if ((m = APP_E_PERFIL.matcher(t)).matches()) return new Lugar(qual(m.group(1)), Acao.PERFIL, m.group(2));
        if ((m = PERFIL.matcher(t)).matches()) return new Lugar(qual(m.group(2)), Acao.PERFIL, m.group(1));
        if ((m = APP_E_BUSCA.matcher(t)).matches()) return new Lugar(qual(m.group(1)), Acao.BUSCA, semPor(m.group(2)));
        if ((m = BUSCA_NO_APP.matcher(t)).matches()) return new Lugar(qual(m.group(2)), Acao.BUSCA, semPor(m.group(1)));
        if ((m = APP_PARA.matcher(t)).matches()) return new Lugar(qual(m.group(1)), Acao.ROTA, m.group(2));
        if ((m = ROTA.matcher(t)).matches()) return new Lugar(m.group(2) == null ? App.WAZE : qual(m.group(2)), Acao.ROTA, m.group(1));
        return null;
    }
    private static String semPor(String s) { return s.replaceFirst("(?iu)^(?:por|pelo|sobre)\\s+", ""); }

    private static App qual(String nome) {
        String n = Comando.limpar(nome).replace(" ", "");
        if (n.contains("map")) return App.MAPS;
        if (n.contains("spot")) return App.SPOTIFY;
        if (n.contains("tube")) return App.YOUTUBE;
        if (n.startsWith("insta")) return App.INSTAGRAM;
        if (n.startsWith("ti")) return App.TIKTOK;
        return App.WAZE;
    }

    private static String c(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

    /** O link que leva até lá. */
    String link() {
        String a = c(alvo), usuario = Comando.limpar(alvo).replaceAll("[^a-z0-9._]", ""), n = Comando.limpar(alvo);
        switch (app) {
            case WAZE:
                if (acao == Acao.ROTA && n.matches("(minha )?casa")) return "https://waze.com/ul?favorite=home&navigate=yes";
                if (acao == Acao.ROTA && n.matches("(o |meu )?(trabalho|servico)")) return "https://waze.com/ul?favorite=work&navigate=yes";
                return "https://waze.com/ul?q=" + a + (acao == Acao.ROTA ? "&navigate=yes" : "");
            case MAPS: return acao == Acao.ROTA ? "https://www.google.com/maps/dir/?api=1&destination=" + a : "https://www.google.com/maps/search/?api=1&query=" + a;
            case SPOTIFY: return "spotify:search:" + a;
            case YOUTUBE: return acao == Acao.PERFIL && alvo.startsWith("@") ? "https://www.youtube.com/@" + usuario : "https://www.youtube.com/results?search_query=" + a;
            case INSTAGRAM: return acao == Acao.PERFIL ? "https://www.instagram.com/" + usuario + "/" : "https://www.instagram.com/explore/tags/" + n.replaceAll("[^a-z0-9]", "") + "/";
            default: return acao == Acao.PERFIL ? "https://www.tiktok.com/@" + usuario : "https://www.tiktok.com/search?q=" + a;
        }
    }
}
