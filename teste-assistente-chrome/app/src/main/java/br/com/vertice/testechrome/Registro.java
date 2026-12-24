package br.com.vertice.testechrome;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.*;

/** Sites abertos pelo app e o relatório do teste. Fica só no celular. */
final class Registro {
    static final int MAXIMO = 3;
    static final class Site {
        final String dominio, titulo;
        Site(String d, String t) { dominio = d; titulo = t; }
    }
    private final SharedPreferences p;
    static volatile Runnable aoMudar;

    Registro(Context c) { p = c.getSharedPreferences("teste", Context.MODE_PRIVATE); }

    synchronized List<Site> sites() {
        List<Site> l = new ArrayList<>();
        for (String linha : p.getString("sites", "").split("\n")) {
            String[] x = linha.split("\t", 2);
            if (x.length == 2) l.add(new Site(x[0], x[1]));
        }
        return l;
    }
    private void gravar(List<Site> l) {
        StringBuilder b = new StringBuilder();
        for (Site s : l) b.append(s.dominio).append('\t').append(s.titulo.replaceAll("\\s+", " ")).append('\n');
        p.edit().putString("sites", b.toString()).apply();
        avisar();
    }
    synchronized void guardar(String dominio, String titulo) {
        List<Site> l = sites();
        l.removeIf(s -> s.dominio.equals(dominio));
        l.add(new Site(dominio, titulo == null ? "" : titulo));
        gravar(l);
    }
    synchronized void tirar(String dominio) {
        List<Site> l = sites();
        l.removeIf(s -> s.dominio.equals(dominio));
        gravar(l);
    }
    synchronized void esquecerSites() { gravar(new ArrayList<>()); }

    synchronized void anotar(String linha) {
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String t = p.getString("relatorio", "") + hora + "  " + linha + "\n";
        if (t.length() > 12000) t = t.substring(t.length() - 12000);
        p.edit().putString("relatorio", t).apply();
        avisar();
    }
    String relatorio() { return p.getString("relatorio", ""); }
    void apagarRelatorio() { p.edit().remove("relatorio").apply(); avisar(); }
    private void avisar() { Runnable r = aoMudar; if (r != null) r.run(); }
}
