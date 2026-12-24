package br.com.vertice.recorte;

import java.util.*;
import java.util.regex.*;

/** O que o assistente entende e responde falando. Java puro, para poder ser testado sozinho. */
final class Assistente {
    private Assistente() { }

    /** O ditado escreve "ok" de vários jeitos. */
    private static final Pattern CHAMADO = Pattern.compile("(?iu)\\b(?:ok|okay|okey|okei|oquei|o\\.?k\\.?|hey|ei|oi|ol[áa])[\\s,]+(?:o\\s+)?assistentes?\\b[\\s,.!:]*");

    /** null = não chamou; "" = só chamou; senão, o pedido que veio depois do nome. */
    static String depoisDoNome(String ouvido) {
        Matcher m = CHAMADO.matcher(ouvido);
        String resto = null;
        while (m.find()) resto = ouvido.substring(m.end()).trim(); // vale a última chamada
        return resto;
    }

    static boolean ehParar(String s) { return Comando.limpar(s).replaceAll("[.!?]", "").matches("(ok )?(para|pare|parar|chega|cancela|cancelar|pode parar)( ai| agora| isso)?"); }
    static boolean ehDesligar(String s) { return Comando.limpar(s).matches("(pode )?(desliga|desligar|desligue|desativa|desative|desativar)( o| a)? (assistente|voz|microfone|escuta).*|para de (escutar|ouvir).*|tchau.*"); }
    static boolean ehLigar(String s) { return Comando.limpar(s).matches("(pode )?(liga|ligar|ligue|ativa|ative|ativar)( o| a)? (ok )?(assistente|voz).*"); }

    /** Respostas que não precisam abrir nada. null = é um pedido para o Recorte. */
    static String responder(String pedido, Calendar agora) {
        String p = Comando.limpar(pedido).replaceAll("[.!?,]", "").trim();
        if (p.matches("(muito |valeu )?obrigad[oa].*|valeu.*")) return "De nada!";
        if (p.matches("(oi |ola )?(bom dia|boa tarde|boa noite|oi|ola|tudo bem)( assistente| tudo bem)?")) {
            int h = agora.get(Calendar.HOUR_OF_DAY);
            return (h < 12 && h >= 5 ? "Bom dia" : h < 18 && h >= 12 ? "Boa tarde" : "Boa noite") + "! O que você quer abrir?";
        }
        if (p.matches("(me )?((diz|fala|diga|sabe) )?(que horas? (e|sao)( agora)?|as horas)")) {
            int h = agora.get(Calendar.HOUR_OF_DAY), m = agora.get(Calendar.MINUTE);
            return (h == 1 ? "É " : h == 0 ? "É " : "São ") + (h == 0 ? "meia-noite" : h == 1 ? "1 hora" : h + " horas") + (m == 0 ? "" : " e " + m + (m == 1 ? " minuto" : " minutos")) + ".";
        }
        if (p.matches("((me )?(diz|fala|diga|sabe) )?(hoje e )?(que dia (e hoje|e|estamos)|qual (e )?a data( de hoje)?|a data de hoje)( hoje)?")) {
            String[] dias = {"domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado"};
            String[] meses = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"};
            int d = agora.get(Calendar.DAY_OF_MONTH);
            return "Hoje é " + dias[agora.get(Calendar.DAY_OF_WEEK) - 1] + ", " + (d == 1 ? "primeiro" : d) + " de " + meses[agora.get(Calendar.MONTH)] + ".";
        }
        if (p.matches("(me )?ajud[ae].*|o que (voce|vc) (faz|sabe fazer|pode fazer).*|quais (sao )?os comandos.*"))
            return "Eu abro sites e aplicativos, procuro dentro do site, rolo a página, pesquiso no Google, tiro print e crio pastas no Drive. Por exemplo: entra na Natura e procura perfume.";
        return null;
    }

    /** O que ele fala antes de fazer. No máximo dois passos, para não ficar comprido. */
    static String anunciar(List<Comando> lista) {
        List<String> l = new ArrayList<>();
        for (Comando c : lista) {
            String a = c.alvo == null ? "" : c.alvo.equals(Comando.TODOS) ? "todos" : c.alvo.replaceAll("(?i)\\.com(\\.br)?$", "");
            String onde = c.noChrome ? " no Chrome" : "";
            switch (c.tipo) {
                case ABRIR: l.add("abrindo " + a + onde); break;
                case ENTRAR: l.add("entrando em " + a); break;
                case MOSTRAR: l.add("mostrando " + a); break;
                case FECHAR: l.add("fechando" + (a.isEmpty() ? "" : " " + a)); break;
                case PESQUISAR: l.add("pesquisando " + a + onde); break;
                case PROCURAR: l.add("procurando " + a); break;
                case TOCAR: l.add("tocando em " + a); break;
                case ROLAR: l.add("rolando a página"); break;
                case VOLTAR: l.add("voltando"); break;
                default: l.add(c.modo == Comando.Modo.PAGINA ? "fotografando a página" : c.modo == Comando.Modo.TELA ? "tirando o print" : "toque na imagem que você quer salvar");
            }
        }
        return frase(l);
    }
    static String anunciar(Lugar l) {
        return frase(Collections.singletonList(l.acao == Lugar.Acao.ROTA ? "abrindo o caminho para " + l.alvo : l.acao == Lugar.Acao.PERFIL ? "abrindo o perfil " + l.alvo + " no " + l.app.nome
                : "procurando " + l.alvo + " no " + l.app.nome));
    }
    private static String frase(List<String> l) {
        if (l.isEmpty()) return "";
        String s = String.join(" e ", l.subList(0, Math.min(2, l.size())));
        return Character.toUpperCase(s.charAt(0)) + s.substring(1) + ".";
    }
}
