package br.com.vertice.recorte;

import android.content.SharedPreferences;
import android.os.Handler;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.function.Consumer;
import org.json.*;

/** Fala com o script que está na conta Google da própria pessoa. O link e a chave ficam só neste celular. */
final class Ponte {
    private final SharedPreferences guarda;
    private final Handler h;
    Ponte(SharedPreferences guarda, Handler h) { this.guarda = guarda; this.h = h; }

    boolean ligada() { return guarda.contains("link"); }
    void desligar() { guarda.edit().remove("link").apply(); }

    private String chave() {
        String c = guarda.getString("chave", null);
        if (c == null) {
            byte[] b = new byte[20];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            c = s.toString();
            guarda.edit().putString("chave", c).apply();
        }
        return c;
    }

    /** Testa o link e, se responder, guarda. Entrega null se deu certo, ou o motivo. */
    void ligar(String link, Consumer<String> fim) {
        pedir(link, new String[]{"acao", "teste"}, r -> {
            String erro = erro(r, null);
            if (erro == null) guarda.edit().putString("link", link).apply();
            fim.accept(erro);
        });
    }

    interface Criada { void pronto(String erro, String nome, String link, boolean existia); }
    void criar(Pasta p, Criada fim) {
        String[] campos = p.dentro == null ? new String[]{"acao", "pasta", "nome", p.nome} : new String[]{"acao", "pasta", "nome", p.nome, "dentro", p.dentro};
        pedir(guarda.getString("link", ""), campos, r -> {
            String e = erro(r, p.dentro);
            if (e != null) { fim.pronto(e, null, null, false); return; }
            String l = r.optString("link");
            fim.pronto(null, r.optString("nome", p.nome), l.startsWith("https://drive.google.com/") ? l : null, r.optBoolean("existia"));
        });
    }

    private static String erro(JSONObject r, String dentro) {
        if (r.optBoolean("ok")) return null;
        switch (r.optString("erro")) {
            case "internet": return "Não consegui falar com o Google. Confira a internet e tente de novo.";
            case "chave": return "Esse script já está ligado a outro celular. No Google, rode a função esquecerCelular e ligue de novo.";
            case "dentro": return "Não achei a pasta “" + dentro + "” no seu Drive.";
            case "google": return "O Google não deixou mexer no Drive. Abra o script, autorize de novo e tente outra vez.";
            default: return "O link não respondeu como devia. No Google, confira se em “Quem pode acessar” está “Qualquer pessoa”.";
        }
    }

    private void pedir(String link, String[] campos, Consumer<JSONObject> fim) {
        String chave = chave();
        new Thread(() -> {
            JSONObject r = new JSONObject();
            try {
                try { r = new JSONObject(enviar(link, campos, chave)); }
                catch (IOException e) { r.put("erro", e instanceof FileNotFoundException ? "link" : "internet"); }
                catch (JSONException e) { r = new JSONObject().put("erro", "link"); } // veio uma página, não a resposta
            } catch (JSONException e) { /* não acontece: só textos simples */ }
            JSONObject pronto = r;
            h.post(() -> fim.accept(pronto));
        }).start();
    }

    private static String enviar(String link, String[] campos, String chave) throws IOException, JSONException {
        JSONObject o = new JSONObject().put("chave", chave);
        for (int i = 0; i < campos.length; i += 2) o.put(campos[i], campos[i + 1]);
        HttpURLConnection c = (HttpURLConnection) new URL(link).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(40000);
            c.setDoOutput(true);
            c.setInstanceFollowRedirects(false); // segue na mão, só dentro do Google
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream s = c.getOutputStream()) { s.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            for (int volta = 0; volta < 4 && c.getResponseCode() / 100 == 3; volta++) {
                URL para = new URL(c.getURL(), String.valueOf(c.getHeaderField("Location")));
                c.disconnect();
                if (!para.getProtocol().equals("https") || !para.getHost().equals("script.googleusercontent.com") && !para.getHost().equals("script.google.com")) return "";
                c = (HttpURLConnection) para.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(40000);
            }
            if (c.getResponseCode() != 200) return "";
            try (InputStream s = c.getInputStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                for (int n; (n = s.read(buf)) > 0 && b.size() < 100000; ) b.write(buf, 0, n);
                return b.toString("UTF-8");
            }
        } finally { c.disconnect(); }
    }
}
