package br.com.vertice.recorte;

import java.util.regex.*;

/** Entende "cria uma pasta clientes no drive". Java puro, para poder ser testado sozinho. */
final class Pasta {
    /** null = a pessoa não disse o nome. */
    final String nome;
    /** null = direto em Meu Drive. */
    final String dentro;
    Pasta(String nome, String dentro) { this.nome = nome; this.dentro = dentro; }
    @Override public String toString() { return nome + " em " + dentro; }

    private static final String DRIVE = "(?:(?:l[aá]\\s+)?(?:n[oa]|dentro d[oa])\\s+(?:meu\\s+)?(?:google\\s+)?drive)";
    private static final Pattern PEDIDO = Pattern.compile("(?iu)^(?:por favor\\s+)?(?:(?:pode|quero que|me)\\s+)?(?:cri[ae]r?|faz|faça|fazer|abr[ae]r?|nova)\\s+(?:" + DRIVE + "\\s+)?(?:uma?\\s+)?(?:nova\\s+)?pasta(?:\\s+nova)?(?:\\s+(.+))?$");
    private static final Pattern DENTRO = Pattern.compile("(?iu)^(.*?)\\s*\\b(?:dentro\\s+d[aeo]|n[ao]\\s+pasta)\\s+(?:pasta\\s+)?(.+)$");

    /** null = não é um pedido de pasta. */
    static Pasta ler(String texto) {
        String t = texto.trim().replaceAll("[.!?]+$", "");
        Matcher m = PEDIDO.matcher(t);
        if (!m.matches()) return null;
        // "abre a pasta" é abrir, não criar; "abre uma pasta nova" é criar.
        if (Comando.limpar(t).startsWith("abr") && !Comando.limpar(t).matches(".*\\b(nova|uma) .*pasta.*|.*pasta nova.*")) return null;
        String r = m.group(1) == null ? "" : m.group(1);
        r = r.replaceAll("(?iu)(^|\\s+)" + DRIVE + "(?=\\s|$)", " ").trim();
        String dentro = null;
        Matcher d = DENTRO.matcher(r);
        if (d.matches()) { r = d.group(1).trim(); dentro = arrumar(d.group(2)); }
        return new Pasta(arrumar(r), dentro);
    }

    /** Tira "chamada", "com o nome", "de" e as aspas; começa com maiúscula. */
    static String arrumar(String s) {
        s = s.trim().replaceFirst("(?iu)^(?:chamad[ao]|(?:com|de)\\s+(?:o\\s+)?nome(?:\\s+de)?|que se chama|e coloca o nome(?:\\s+de)?)(?:\\s+|$)", "")
                .replaceFirst("(?iu)^(?:de|do|da|dos|das|para|pra|pro)(?:\\s+(?:o|a|os|as))?(?:\\s+|$)", "").replaceAll("^[\"“”'‘’]+|[\"“”'‘’.!?,]+$", "").trim();
        if (s.isEmpty()) return null;
        if (s.length() > 100) s = s.substring(0, 100).trim();
        return s.substring(0, 1).toUpperCase(new java.util.Locale("pt", "BR")) + s.substring(1);
    }

    /** O link que o Google dá no fim. Só esse formato é aceito, para o app não mandar nada a outro lugar. */
    static String link(String s) {
        Matcher m = Pattern.compile("https://script\\.google\\.com/(?:a/macros/[\\w.-]+|macros)/s/[\\w-]{20,}/exec").matcher(s == null ? "" : s);
        return m.find() ? m.group() : null;
    }
}
