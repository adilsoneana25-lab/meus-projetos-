package br.com.vertice.testechrome;

/** Roda com: javac -d /tmp/t app/src/main/java/.../Comando.java testes/TesteComando.java && java -cp /tmp/t ...TesteComando */
public class TesteComando {
    static int falhas = 0;
    static void igual(Object obtido, Object esperado) {
        boolean ok = String.valueOf(obtido).equals(String.valueOf(esperado));
        if (!ok) falhas++;
        System.out.println((ok ? "ok    " : "FALHA ") + obtido + (ok ? "" : "  esperado " + esperado));
    }
    public static void main(String[] a) {
        igual(Comando.ler("Abre o site da Apple e o da Natura"), "[ABRIR:apple, ABRIR:natura]");
        igual(Comando.ler("abre apple.com.br, natura.com.br e awwwards"), "[ABRIR:apple.com.br, ABRIR:natura.com.br, ABRIR:awwwards]");
        igual(Comando.ler("Tira print da Natura e fecha"), "[PRINT:natura, FECHAR:null]");
        igual(Comando.ler("tire print do site"), "[PRINT:null]");
        igual(Comando.ler("Fecha a Natura."), "[FECHAR:natura]");
        igual(Comando.ler("feche o mesmo site"), "[FECHAR:null]");
        igual(Comando.ler("abre a natura, tira print e fecha a apple"), "[ABRIR:natura, PRINT:null, FECHAR:apple]");
        igual(Comando.ler("abre grão café"), "[ABRIR:grao cafe]");
        igual(Comando.ler("bom dia"), "[]");
        igual(Comando.ler(""), "[]");
        igual(Comando.endereco("Apple"), "https://apple.com/br");
        igual(Comando.endereco("http://exemplo.com/a?b=1"), "https://exemplo.com/a?b=1");
        igual(Comando.endereco("grao cafe"), null);
        igual(Comando.endereco("javascript:alert(1)"), null);
        igual(Comando.endereco("file:///sdcard/x.html"), null);
        igual(Comando.dominio("https://www.Apple.com/br/"), "apple.com");
        igual(Comando.dominio("Pesquise ou digite um URL"), null);
        igual(Comando.mesmoSite("loja.natura.com.br", "natura.com.br"), true);
        igual(Comando.mesmoSite("minhanatura.com.br", "natura.com.br"), false);
        igual(Comando.mesmoSite(null, "natura.com.br"), false);
        if (falhas > 0) { System.out.println(falhas + " falha(s)"); System.exit(1); }
    }
}
