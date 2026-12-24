package br.com.vertice.testechrome;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.Display;
import android.view.accessibility.*;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * Abre, fotografa e fecha abas do Chrome.
 * Regra principal: só fecha uma aba que o próprio app abriu e cujo endereço foi conferido na hora.
 */
public class ServicoChrome extends AccessibilityService {
    static final String CHROME = "com.android.chrome";
    static volatile ServicoChrome ativo;

    private static final Set<String> TEXTOS_FECHAR = new HashSet<>(Arrays.asList(
            "fechar guia", "fechar aba", "fechar esta guia", "fechar esta aba", "close tab", "close this tab"));

    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private volatile boolean parar;
    private volatile boolean ocupado;
    private Registro registro;
    private PainelFlutuante painel;

    static final class Falha extends Exception { Falha(String m) { super(m); } }

    @Override protected void onServiceConnected() {
        registro = new Registro(this);
        painel = new PainelFlutuante(this);
        ativo = this;
        try {
            registro.anotar("Permissão ligada. Chrome " + getPackageManager().getPackageInfo(CHROME, 0).versionName
                    + ", Android " + Build.VERSION.RELEASE + ", " + Build.MODEL);
        } catch (Exception e) { registro.anotar("Não achei o Chrome neste celular."); }
        principal.post(vigia);
    }

    /** O botão flutuante só aparece com o Chrome na frente. */
    private final Runnable vigia = new Runnable() {
        @Override public void run() {
            if (ativo != ServicoChrome.this) return;
            if (!ocupado) painel.mostrar(chromeNaFrente());
            principal.postDelayed(this, 1000);
        }
    };

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { parar = true; }
    @Override public boolean onUnbind(Intent i) { desligar(); return super.onUnbind(i); }
    @Override public void onDestroy() { desligar(); super.onDestroy(); }
    private void desligar() {
        parar = true;
        if (ativo == this) ativo = null;
        principal.removeCallbacks(vigia);
        if (painel != null) painel.mostrar(false);
        fila.shutdown();
    }

    void pararAgora() { parar = true; }
    boolean estaOcupado() { return ocupado; }

    void executar(String texto) {
        if (ocupado) { painel.avisar("Ainda estou fazendo o pedido anterior."); return; }
        List<Comando> lista = Comando.ler(texto);
        if (lista.isEmpty()) {
            painel.avisar("Não entendi. Comece com abre, print ou fecha.");
            registro.anotar("Não entendi: " + texto);
            return;
        }
        ocupado = true;
        parar = false;
        registro.anotar("Pedido: " + texto);
        painel.trabalhando(true);
        fila.execute(() -> {
            String resultado = "";
            try {
                for (Comando c : lista) {
                    long inicio = SystemClock.elapsedRealtime();
                    resultado = c.tipo == Comando.Tipo.ABRIR ? abrir(c.alvo)
                            : c.tipo == Comando.Tipo.PRINT ? print(c.alvo) : fechar(c.alvo);
                    registro.anotar("OK  " + resultado + " (" + (SystemClock.elapsedRealtime() - inicio) / 1000 + "s)");
                }
            } catch (Falha f) {
                resultado = f.getMessage();
                registro.anotar("NÃO  " + resultado);
            } catch (Exception e) {
                resultado = "Deu um erro inesperado. Veja o relatório no app.";
                registro.anotar("ERRO  " + e);
            }
            ocupado = false;
            painel.trabalhando(false);
            painel.avisar(resultado);
        });
    }

    // ---------- abrir ----------

    private String abrir(String alvo) throws Falha {
        String url = Comando.endereco(alvo);
        if (url == null) throw new Falha(alvo == null ? "Qual site eu abro?"
                : "Não sei o endereço de “" + alvo + "”. Digite completo, como loja.com.br");
        String dominio = Comando.dominio(url);
        for (Registro.Site s : registro.sites())
            if (Comando.mesmoSite(s.dominio, dominio)) { irPara(s); return s.dominio + " já estava aberto"; }
        if (registro.sites().size() >= Registro.MAXIMO)
            throw new Falha("Já tem " + Registro.MAXIMO + " sites abertos. Feche um antes.");

        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(CHROME)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("create_new_tab", true);
        iniciar(i);
        String visto = esperar(15000, () -> {
            String d = dominioNaTela();
            return Comando.mesmoSite(d, dominio) ? d : null;
        });
        if (visto == null) throw new Falha("Abri " + dominio + ", mas apareceu “" + dominioNaTela()
                + "”. Não vou controlar essa aba.");
        String titulo = esperar(8000, this::tituloDaPagina);
        dormir(1500);
        String depois = tituloDaPagina();
        registro.guardar(visto, depois != null ? depois : titulo);
        return "Abri " + visto;
    }

    // ---------- print ----------

    private String print(String alvo) throws Falha {
        if (alvo != null) irPara(achar(alvo)); else trazerChrome();
        String dominio = dominioNaTela();
        painel.esconderParaFoto(true);
        try {
            dormir(500);
            for (int t = 0; t < 3; t++) {
                Rect area = areaDaPagina();
                Object r = fotografar();
                if (r instanceof ScreenshotResult) return "Print salvo na galeria: " + salvar((ScreenshotResult) r, area, dominio);
                registro.anotar("Print falhou, código " + r);
                dormir(1200);
            }
            throw new Falha("O Android não deixou tirar print desta tela (acontece em guia anônima).");
        } finally { painel.esconderParaFoto(false); }
    }

    private Object fotografar() throws Falha {
        CompletableFuture<Object> f = new CompletableFuture<>();
        takeScreenshot(Display.DEFAULT_DISPLAY, Runnable::run, new TakeScreenshotCallback() {
            @Override public void onSuccess(ScreenshotResult s) { f.complete(s); }
            @Override public void onFailure(int codigo) { f.complete(codigo); }
        });
        try { return f.get(5, TimeUnit.SECONDS); } catch (Exception e) { return "sem resposta"; }
    }

    private String salvar(ScreenshotResult s, Rect area, String dominio) throws Falha {
        Bitmap b;
        try (HardwareBuffer h = s.getHardwareBuffer()) {
            Bitmap hw = Bitmap.wrapHardwareBuffer(h, s.getColorSpace());
            if (hw == null) throw new Falha("O print veio vazio.");
            b = hw.copy(Bitmap.Config.ARGB_8888, false);
        }
        if (area != null && area.intersect(0, 0, b.getWidth(), b.getHeight()) && area.width() > 200 && area.height() > 200)
            b = Bitmap.createBitmap(b, area.left, area.top, area.width(), area.height());
        String nome = (dominio == null ? "site" : dominio) + "_"
                + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date()) + ".png";
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, nome);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Referencias");
        Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (OutputStream o = u == null ? null : getContentResolver().openOutputStream(u)) {
            if (o == null || !b.compress(Bitmap.CompressFormat.PNG, 100, o)) throw new Falha("Não consegui salvar o print.");
        } catch (java.io.IOException e) { throw new Falha("Não consegui salvar o print."); }
        return nome;
    }

    // ---------- fechar ----------

    private String fechar(String alvo) throws Falha {
        trazerChrome();
        final Registro.Site s = alvo != null ? achar(alvo) : daTela();
        if (alvo != null) irPara(s);
        conferir(s);
        AccessibilityNodeInfo botao = porId("tab_switcher_button");
        if (botao == null || !botao.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
            anotarTela();
            throw new Falha("Não achei o botão de abas do Chrome. Não fechei nada.");
        }
        AccessibilityNodeInfo item = esperar(3000, this::itemFechar);
        if (item == null) {
            anotarTela();
            performGlobalAction(GLOBAL_ACTION_BACK);
            throw new Falha("O menu de fechar aba não apareceu. Não fechei nada.");
        }
        // Com o menu aberto o Chrome costuma esconder o endereço. Se ele aparecer, tem que ser o mesmo conferido acima.
        if (dominioNaTela() != null) try { conferir(s); } catch (Falha f) { performGlobalAction(GLOBAL_ACTION_BACK); throw f; }
        if (!clicar(item)) {
            performGlobalAction(GLOBAL_ACTION_BACK);
            throw new Falha("O Chrome não aceitou o toque em fechar. Não fechei nada.");
        }
        dormir(400);
        Boolean mudou = esperar(5000, () -> saiuDe(s) ? true : null);
        if (mudou == null) throw new Falha("Pedi para fechar " + s.dominio + ", mas não consegui confirmar.");
        registro.tirar(s.dominio);
        return "Fechei " + s.dominio;
    }

    private Registro.Site daTela() throws Falha {
        String d = esperar(2500, this::dominioNaTela);
        for (Registro.Site x : registro.sites()) if (Comando.mesmoSite(x.dominio, d)) return x;
        throw new Falha("Não fechei: o site da tela (" + d + ") não foi aberto por mim.");
    }

    private void conferir(Registro.Site s) throws Falha {
        String d = esperar(2500, this::dominioNaTela);
        if (!Comando.mesmoSite(d, s.dominio))
            throw new Falha("Não fechei: era para ser " + s.dominio + ", mas a tela mostra " + d + ".");
    }

    /** Só confirma com prova: outro endereço, a página inicial ou a lista de abas na tela. */
    private boolean saiuDe(Registro.Site s) {
        String d = dominioNaTela();
        if (d != null) return !Comando.mesmoSite(d, s.dominio);
        return itemFechar() == null && (porId("search_box_text") != null || porId("tab_title") != null || porId("new_tab_view") != null);
    }

    private AccessibilityNodeInfo itemFechar() {
        for (AccessibilityNodeInfo raiz : raizesDoChrome()) {
            AccessibilityNodeInfo n = varrer(raiz, x -> {
                CharSequence t = x.getText() != null ? x.getText() : x.getContentDescription();
                return t != null && TEXTOS_FECHAR.contains(Comando.limpar(t.toString()));
            });
            if (n != null) return n;
        }
        return null;
    }

    // ---------- trocar de aba ----------

    private Registro.Site achar(String alvo) throws Falha {
        String d = Comando.dominio(Comando.endereco(alvo));
        String nome = Comando.limpar(alvo).replace(" ", "");
        List<Registro.Site> bate = new ArrayList<>();
        for (Registro.Site s : registro.sites())
            if (d != null ? Comando.mesmoSite(s.dominio, d) : s.dominio.contains(nome)) bate.add(s);
        if (bate.size() == 1) return bate.get(0);
        throw new Falha(bate.isEmpty() ? "“" + alvo + "” não está na lista de sites que eu abri."
                : "Tem mais de um site parecido com “" + alvo + "”. Digite o endereço.");
    }

    /**
     * Deixa a aba do site na tela, ou falha. O título só ajuda a escolher por onde começar;
     * quem confirma é o endereço.
     */
    private void irPara(Registro.Site s) throws Falha {
        trazerChrome();
        esperar(2500, this::dominioNaTela);
        if (chegou(s)) return;
        Set<String> tentados = new HashSet<>();
        for (int tentativa = 0; tentativa < 8; tentativa++) {
            abrirListaDeAbas();
            AccessibilityNodeInfo cartao = procurarCartao(s.titulo, tentados);
            if (cartao == null) { voltar(); break; }
            tentados.add(textoDe(cartao));
            if (!clicar(cartao)) { voltar(); continue; }
            dormir(500);
            esperar(6000, this::dominioNaTela);
            if (chegou(s)) { dormir(700); return; }
        }
        throw new Falha("Não achei a aba de " + s.dominio + ". Se você já fechou, toque em Limpar esta lista no app.");
    }

    private boolean chegou(Registro.Site s) {
        if (!Comando.mesmoSite(dominioNaTela(), s.dominio)) return false;
        String t = tituloDaPagina();
        if (t != null && !t.equals(s.titulo)) registro.guardar(s.dominio, t);
        return true;
    }

    private void abrirListaDeAbas() throws Falha {
        if (porId("tab_title") != null) return;
        AccessibilityNodeInfo botao = esperar(3000, () -> porId("tab_switcher_button"));
        if (botao == null || !clicar(botao)) { anotarTela(); throw new Falha("Não achei o botão de abas do Chrome."); }
        if (esperar(5000, () -> porId("tab_title")) == null) { anotarTela(); voltar(); throw new Falha("A lista de abas não abriu."); }
        dormir(500);
    }

    /** Primeiro a aba com o título guardado; sem ela, a próxima ainda não olhada. */
    private AccessibilityNodeInfo procurarCartao(String titulo, Set<String> tentados) throws Falha {
        for (int passo = 0; passo < 9; passo++) {
            AccessibilityNodeInfo exato = null, outro = null;
            for (AccessibilityNodeInfo raiz : raizesDoChrome())
                for (AccessibilityNodeInfo n : raiz.findAccessibilityNodeInfosByViewId(CHROME + ":id/tab_title")) {
                    String t = textoDe(n);
                    if (tentados.contains(t)) continue;
                    if (!titulo.isEmpty() && t.equals(titulo.trim())) {
                        if (exato != null) { voltar(); throw new Falha("Tem duas abas com o mesmo título. Não mexi em nada."); }
                        exato = n;
                    } else if (outro == null) outro = n;
                }
            if (exato != null) return exato;
            if (outro != null) return outro;
            AccessibilityNodeInfo lista = varrerTudo(AccessibilityNodeInfo::isScrollable);
            if (lista == null) return null;
            lista.performAction(passo < 4 ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            dormir(400);
        }
        return null;
    }

    private static String textoDe(AccessibilityNodeInfo n) {
        return n.getText() == null ? "" : n.getText().toString().replaceAll("\\s+", " ").trim();
    }

    private void voltar() { performGlobalAction(GLOBAL_ACTION_BACK); }

    // ---------- leitura da tela (só janelas do Chrome) ----------

    private void trazerChrome() throws Falha {
        if (chromeNaFrente()) return;
        Intent i = getPackageManager().getLaunchIntentForPackage(CHROME);
        if (i == null) throw new Falha("O Chrome não está instalado ou está desativado.");
        iniciar(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (esperar(6000, () -> chromeNaFrente() ? true : null) == null)
            throw new Falha("Não consegui trazer o Chrome para a frente.");
        dormir(600);
    }

    private void iniciar(Intent i) throws Falha {
        try { startActivity(i); }
        catch (ActivityNotFoundException e) { throw new Falha("O Chrome não está instalado ou está desativado."); }
    }

    boolean chromeNaFrente() {
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null) return CHROME.contentEquals(r.getPackageName() == null ? "" : r.getPackageName());
        }
        return false;
    }

    private List<AccessibilityNodeInfo> raizesDoChrome() {
        List<AccessibilityNodeInfo> l = new ArrayList<>();
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null && r.getPackageName() != null && CHROME.contentEquals(r.getPackageName())) l.add(r);
        }
        return l;
    }

    private AccessibilityNodeInfo porId(String id) {
        for (AccessibilityNodeInfo r : raizesDoChrome()) {
            List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId(CHROME + ":id/" + id);
            if (!l.isEmpty()) return l.get(0);
        }
        return null;
    }

    private String dominioNaTela() {
        AccessibilityNodeInfo n = porId("url_bar");
        return n == null || n.getText() == null || n.isFocused() ? null : Comando.dominio(n.getText().toString());
    }

    private AccessibilityNodeInfo pagina() {
        return varrerTudo(n -> n.getClassName() != null && "android.webkit.WebView".contentEquals(n.getClassName()));
    }
    private String tituloDaPagina() {
        AccessibilityNodeInfo n = pagina();
        if (n == null || n.getText() == null) return null;
        String t = n.getText().toString().replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? null : t;
    }
    private Rect areaDaPagina() {
        AccessibilityNodeInfo n = pagina();
        if (n == null) return null;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return r;
    }

    private interface Teste { boolean ok(AccessibilityNodeInfo n); }
    private AccessibilityNodeInfo varrerTudo(Teste t) {
        for (AccessibilityNodeInfo r : raizesDoChrome()) { AccessibilityNodeInfo n = varrer(r, t); if (n != null) return n; }
        return null;
    }
    /** Busca em largura, com limite para não travar em página grande. */
    private static AccessibilityNodeInfo varrer(AccessibilityNodeInfo raiz, Teste t) {
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(raiz);
        for (int vistos = 0; !q.isEmpty() && vistos < 600; vistos++) {
            AccessibilityNodeInfo n = q.poll();
            if (t.ok(n)) return n;
            if (n.getClassName() != null && "android.webkit.WebView".contentEquals(n.getClassName())) continue;
            for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo f = n.getChild(i); if (f != null) q.add(f); }
        }
        return null;
    }

    private static boolean clicar(AccessibilityNodeInfo n) {
        for (int i = 0; n != null && i < 6; i++, n = n.getParent())
            if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        return false;
    }

    /** Para corrigir o app: guarda só os nomes técnicos dos botões do Chrome, nunca o texto da página. */
    private void anotarTela() {
        Set<String> ids = new TreeSet<>();
        varrerTudo(n -> {
            String id = n.getViewIdResourceName();
            if (id != null && id.startsWith(CHROME)) ids.add(id.substring(id.indexOf('/') + 1));
            return false;
        });
        registro.anotar("Botões vistos: " + ids);
    }

    private void dormir(long ms) throws Falha {
        long fim = SystemClock.elapsedRealtime() + ms;
        do {
            if (parar) throw new Falha("Parei, como você pediu.");
            SystemClock.sleep(Math.min(100, ms));
        } while (SystemClock.elapsedRealtime() < fim);
    }
    private <T> T esperar(long ms, Supplier<T> s) throws Falha {
        long fim = SystemClock.elapsedRealtime() + ms;
        do {
            T v = s.get();
            if (v != null) return v;
            dormir(200);
        } while (SystemClock.elapsedRealtime() < fim);
        return null;
    }
}
