package br.com.vertice.recorte;

import java.util.*;

/** Sites abertos. Java puro, sem Android, para poder ser testado sozinho. */
final class Abas {
    static final int MAXIMO = 3;

    static class Aba {
        /** Endereço pedido; continua valendo se o site levar para outro domínio. */
        final String pedido;
        String url;
        Aba(String url) { this.url = url; pedido = Comando.dominio(url); }
        String dominio() { String d = Comando.dominio(url); return d == null ? pedido : d; }
        /** Nome curto para a aba: loja.natura.com.br -> natura. */
        String nome() {
            if (Comando.ehPesquisa(url)) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]q=([^&#]+)").matcher(url);
                if (m.find()) try { return java.net.URLDecoder.decode(m.group(1), java.nio.charset.StandardCharsets.UTF_8); }
                catch (IllegalArgumentException e) { return "google"; }
            }
            String[] p = dominio().split("\\.");
            int fim = p.length - 1;
            if (fim > 1 && p[fim].length() == 2 && p[fim - 1].matches("com|net|org|gov|edu|co|art|ind")) fim--;
            return p[Math.max(0, fim - 1)];
        }
    }

    final List<Aba> lista = new ArrayList<>();
    Aba atual;

    boolean cheia() { return lista.size() >= MAXIMO; }

    /** Todas as abas que combinam com o nome ou endereço. Quem chama só age se vier exatamente uma. */
    List<Aba> achar(String alvo) {
        String d = Comando.dominio(Comando.endereco(alvo));
        String nome = Comando.limpar(alvo).replace(" ", "");
        List<Aba> bate = new ArrayList<>();
        for (Aba a : lista) {
            boolean sim = d != null ? mesmoSite(a.dominio(), d) || mesmoSite(a.pedido, d)
                    : a.dominio().replace("-", "").contains(nome) || a.pedido.replace("-", "").contains(nome)
                    || Comando.limpar(a.nome()).replace(" ", "").contains(nome);
            if (sim) bate.add(a);
        }
        return bate;
    }

    void abrir(Aba a) { lista.add(a); atual = a; }

    /** Se fechar a da tela, mostra a vizinha. */
    void fechar(Aba a) {
        int i = lista.indexOf(a);
        lista.remove(a);
        if (a == atual) atual = lista.isEmpty() ? null : lista.get(Math.max(0, i - 1));
    }

    static boolean mesmoSite(String a, String b) {
        return a.equals(b) || a.endsWith("." + b) || b.endsWith("." + a);
    }
}
