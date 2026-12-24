package br.com.vertice.recorte;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;

public class TelaPrincipal extends Activity {
    private static final String DRIVE = "com.google.android.apps.docs";

    private final Abas abas = new Abas();
    private final Map<Abas.Aba, WebView> paginas = new HashMap<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout faixa;
    private FrameLayout palco;
    private View vazio;
    private ProgressBar carregando;
    private EditText campo;
    private LinearLayout aviso;
    private TextView avisoTexto, avisoAcao;

    // ---------- montagem ----------

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout raiz = coluna();
        faixa = new LinearLayout(this);
        faixa.setPadding(dp(8), dp(8), dp(8), dp(8));
        raiz.addView(faixa, new LinearLayout.LayoutParams(-1, -2));

        carregando = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        carregando.setProgressTintList(ColorStateList.valueOf(getColor(R.color.texto)));
        carregando.setVisibility(View.INVISIBLE);
        raiz.addView(carregando, new LinearLayout.LayoutParams(-1, dp(4)));

        palco = new FrameLayout(this);
        vazio = telaVazia();
        palco.addView(vazio, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(palco, new LinearLayout.LayoutParams(-1, 0, 1));

        aviso = new LinearLayout(this);
        aviso.setGravity(Gravity.CENTER_VERTICAL);
        aviso.setBackgroundColor(getColor(R.color.botao));
        aviso.setPadding(dp(16), dp(4), dp(8), dp(4));
        avisoTexto = texto("", 15, R.color.botao_texto);
        avisoTexto.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        avisoTexto.setPadding(0, dp(12), dp(8), dp(12));
        aviso.addView(avisoTexto, new LinearLayout.LayoutParams(0, -2, 1));
        avisoAcao = texto("", 15, R.color.botao_texto);
        avisoAcao.setTypeface(null, Typeface.BOLD);
        avisoAcao.setGravity(Gravity.CENTER);
        avisoAcao.setMinHeight(dp(48));
        avisoAcao.setPadding(dp(12), 0, dp(12), 0);
        aviso.addView(avisoAcao);
        aviso.setVisibility(View.GONE);
        raiz.addView(aviso, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout baixo = new LinearLayout(this);
        baixo.setGravity(Gravity.CENTER_VERTICAL);
        baixo.setPadding(dp(12), dp(8), dp(12), dp(8));
        campo = new EditText(this);
        campo.setHint("Ex.: abre apple e natura");
        campo.setSingleLine(true);
        campo.setTextSize(16);
        campo.setTextColor(getColor(R.color.texto));
        campo.setHintTextColor(getColor(R.color.apoio));
        campo.setBackground(caixa(R.color.campo));
        campo.setPadding(dp(16), 0, dp(16), 0);
        campo.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        campo.setOnEditorActionListener((v, acao, tecla) -> {
            if (tecla == null || tecla.getAction() == KeyEvent.ACTION_DOWN) enviar();
            return true;
        });
        baixo.addView(campo, new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams le = new LinearLayout.LayoutParams(-2, dp(52));
        le.setMarginStart(dp(8));
        baixo.addView(botao("Enviar", true, this::enviar), le);
        raiz.addView(baixo, new LinearLayout.LayoutParams(-1, -2));

        raiz.setOnApplyWindowInsetsListener((v, i) -> {
            Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(s.left, s.top, s.right, s.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(raiz);
        restaurar();
        desenhar();
    }

    private View telaVazia() {
        LinearLayout c = coluna();
        c.setPadding(dp(20), dp(24), dp(20), dp(24));
        TextView t = texto("Abra até 3 sites de referência", 24, R.color.texto);
        t.setTypeface(null, Typeface.BOLD);
        c.addView(t);
        TextView s = texto("Digite o pedido lá embaixo ou use o microfone do teclado. Toque num exemplo para testar:", 16, R.color.apoio);
        s.setPadding(0, dp(8), 0, dp(12));
        c.addView(s);
        for (String e : new String[]{"abre apple e natura", "abre awwwards", "abre o drive"}) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(52));
            l.topMargin = dp(8);
            Button b = botao(e, false, () -> executar(e));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            c.addView(b, l);
        }
        ScrollView r = new ScrollView(this);
        r.addView(c);
        return r;
    }

    // ---------- comandos ----------

    private void enviar() {
        String t = campo.getText().toString().trim();
        if (t.isEmpty()) return;
        if (executar(t)) campo.setText("");
        campo.clearFocus();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(campo.getWindowToken(), 0);
    }

    /** Devolve false quando algo não deu certo, para a pessoa poder corrigir o texto. */
    private boolean executar(String texto) {
        esconderAviso();
        List<Comando> lista = Comando.ler(texto);
        if (lista.isEmpty()) { avisar("Não entendi. Comece com abre, mostra ou fecha."); return false; }
        boolean drive = false;
        for (Comando c : lista) {
            if (c.tipo == Comando.Tipo.ABRIR && Comando.ehDrive(c.alvo)) { drive = true; continue; }
            String erro = c.tipo == Comando.Tipo.ABRIR ? abrir(c.alvo)
                    : c.tipo == Comando.Tipo.MOSTRAR ? mostrar(c.alvo)
                    : c.tipo == Comando.Tipo.FECHAR ? fechar(c.alvo)
                    : "O print chega na próxima etapa do app.";
            if (erro != null) { avisar(erro); return false; }
        }
        return !drive || abrirDrive(); // por último, porque sai do Recorte
    }

    private String abrir(String alvo) {
        String url = Comando.endereco(alvo);
        if (url == null) return alvo == null ? "Qual site eu abro?"
                : "Não sei o endereço de “" + alvo + "”. Digite completo, como loja.com.br";
        List<Abas.Aba> ja = abas.achar(alvo);
        if (ja.size() == 1 && Comando.dominio(url).equals(ja.get(0).pedido)) {
            abas.atual = ja.get(0);
            desenhar();
            return null;
        }
        if (abas.cheia()) return "Já tem 3 sites abertos. Feche um antes de abrir " + Comando.dominio(url) + ".";
        abas.abrir(new Abas.Aba(url));
        desenhar();
        return null;
    }

    private String mostrar(String alvo) {
        if (alvo == null) return "Qual site eu mostro?";
        if (Comando.ehDrive(alvo)) return "Para isso, digite: abre o drive";
        List<Abas.Aba> l = abas.achar(alvo);
        if (l.size() != 1) return naoSei(alvo, l);
        abas.atual = l.get(0);
        desenhar();
        return null;
    }

    private String fechar(String alvo) {
        if (abas.lista.isEmpty()) return "Não tem nenhum site aberto.";
        if (Comando.ehDrive(alvo)) return "O Drive é outro app. Feche por ele.";
        if (alvo == null) fecharAba(abas.atual);
        else if (alvo.equals(Comando.TODOS)) for (Abas.Aba a : new ArrayList<>(abas.lista)) fecharAba(a);
        else {
            List<Abas.Aba> l = abas.achar(alvo);
            if (l.size() != 1) return naoSei(alvo, l);
            fecharAba(l.get(0));
        }
        return null;
    }

    private static String naoSei(String alvo, List<Abas.Aba> l) {
        return l.isEmpty() ? "“" + alvo + "” não está aberto."
                : "Tem mais de um site parecido com “" + alvo + "”. Toque na aba que você quer.";
    }

    private void fecharAba(Abas.Aba a) {
        WebView w = paginas.remove(a);
        abas.fechar(a);
        if (w != null) { palco.removeView(w); w.destroy(); }
        desenhar();
    }

    private boolean abrirDrive() {
        Intent i = getPackageManager().getLaunchIntentForPackage(DRIVE);
        if (i == null) { avisar("O app do Google Drive não está instalado."); return false; }
        startActivity(i);
        return true;
    }

    // ---------- desenho ----------

    private void desenhar() {
        faixa.removeAllViews();
        for (Abas.Aba a : abas.lista) {
            boolean sim = a == abas.atual;
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), caixa(sim ? R.color.botao : R.color.campo), null));
            c.setContentDescription("Site " + a.dominio() + (sim ? ", na tela" : ""));
            c.setOnClickListener(v -> { abas.atual = a; desenhar(); });
            TextView n = texto(a.nome(), 15, sim ? R.color.botao_texto : R.color.texto);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            n.setPadding(dp(12), 0, sim ? 0 : dp(12), 0);
            c.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            if (sim) {
                TextView x = texto("×", 22, R.color.botao_texto);
                x.setGravity(Gravity.CENTER);
                x.setContentDescription("Fechar " + a.dominio());
                x.setOnClickListener(v -> fecharAba(a));
                c.addView(x, new LinearLayout.LayoutParams(dp(44), -1));
            }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(48), sim ? 1.3f : 1);
            l.setMarginEnd(dp(8));
            faixa.addView(c, l);
        }
        if (!abas.cheia() && !abas.lista.isEmpty()) {
            Button mais = botao("+", false, () -> {
                campo.setText("abre ");
                campo.setSelection(campo.length());
                campo.requestFocus();
                getSystemService(InputMethodManager.class).showSoftInput(campo, 0);
            });
            mais.setTextSize(22);
            mais.setPadding(0, 0, 0, 0);
            mais.setMinWidth(0);
            mais.setMinimumWidth(0);
            mais.setContentDescription("Abrir outro site");
            faixa.addView(mais, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        faixa.setVisibility(abas.lista.isEmpty() ? View.GONE : View.VISIBLE);
        vazio.setVisibility(abas.lista.isEmpty() ? View.VISIBLE : View.GONE);
        for (Map.Entry<Abas.Aba, WebView> e : paginas.entrySet()) if (e.getKey() != abas.atual) {
            e.getValue().setVisibility(View.GONE);
            e.getValue().onPause();
        }
        if (abas.atual != null) {
            WebView w = paginas.get(abas.atual);
            if (w == null) { w = novaPagina(abas.atual); w.loadUrl(abas.atual.url); }
            w.setVisibility(View.VISIBLE);
            w.onResume();
            progresso(w.getProgress());
        } else progresso(100);
        guardar();
    }

    private void progresso(int p) {
        carregando.setProgress(p);
        carregando.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
    }

    private void avisar(String t) { avisar(t, "Ok", this::esconderAviso, 7000); }
    private void avisar(String t, String acao, Runnable r, long tempo) {
        avisoTexto.setText(t);
        avisoAcao.setText(acao);
        avisoAcao.setOnClickListener(v -> r.run());
        aviso.setVisibility(View.VISIBLE);
        h.removeCallbacksAndMessages(null);
        if (tempo > 0) h.postDelayed(this::esconderAviso, tempo);
    }
    private void esconderAviso() { h.removeCallbacksAndMessages(null); aviso.setVisibility(View.GONE); }

    // ---------- páginas ----------

    @SuppressLint("SetJavaScriptEnabled")
    private WebView novaPagina(Abas.Aba a) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); // os sites de referência não funcionam sem isso
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) { if (a == abas.atual) progresso(p); }
        });
        w.setDownloadListener((u, ua, cd, mime, n) -> avisar("O Recorte não baixa arquivos."));
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String esquema = r.getUrl().getScheme();
                if ("https".equals(esquema)) return false;
                if ("http".equals(esquema)) { v.loadUrl(r.getUrl().buildUpon().scheme("https").build().toString()); return true; }
                if (r.hasGesture()) avisar("Esse botão abre outro app, então não funciona aqui.");
                return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean recarregou) {
                if (!url.startsWith("https://")) return;
                boolean mudou = !a.dominio().equals(Comando.dominio(url));
                a.url = url;
                if (mudou) desenhar(); else guardar();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) naoAbriu(v, a);
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler t, SslError e) { t.cancel(); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                fecharAba(a);
                avisar(a.dominio() + " ficou pesado demais e fechou.", "Abrir de novo", () -> executar("abre " + a.dominio()), 0);
                return true;
            }
        });
        paginas.put(a, w);
        palco.addView(w, new FrameLayout.LayoutParams(-1, -1));
        return w;
    }

    private void naoAbriu(WebView v, Abas.Aba a) {
        v.loadUrl("about:blank");
        if (!abas.lista.contains(a)) return;
        avisar("Não consegui abrir " + a.dominio() + ". Confira o endereço e a internet.", "Tentar de novo", () -> {
            esconderAviso();
            WebView w = paginas.get(a);
            if (w != null) w.loadUrl(a.url);
        }, 0);
    }

    // ---------- ciclo de vida ----------

    @Override public void onBackPressed() {
        WebView w = abas.atual == null ? null : paginas.get(abas.atual);
        if (w != null && w.canGoBack()) w.goBack(); else moveTaskToBack(true);
    }
    @Override protected void onPause() { super.onPause(); for (WebView w : paginas.values()) w.onPause(); }
    @Override protected void onResume() {
        super.onResume();
        WebView w = abas.atual == null ? null : paginas.get(abas.atual);
        if (w != null) w.onResume();
    }
    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        for (WebView w : paginas.values()) { palco.removeView(w); w.destroy(); }
        paginas.clear();
        super.onDestroy();
    }

    private void guardar() {
        StringBuilder b = new StringBuilder();
        for (Abas.Aba a : abas.lista) b.append(a.url).append('\n');
        getPreferences(MODE_PRIVATE).edit().putString("abas", b.toString()).putInt("atual", abas.lista.indexOf(abas.atual)).apply();
    }
    private void restaurar() {
        for (String u : getPreferences(MODE_PRIVATE).getString("abas", "").split("\n"))
            if (Comando.dominio(u) != null && !abas.cheia()) abas.abrir(new Abas.Aba(u));
        int i = getPreferences(MODE_PRIVATE).getInt("atual", -1);
        if (i >= 0 && i < abas.lista.size()) abas.atual = abas.lista.get(i);
    }

    // ---------- peças ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout coluna() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private GradientDrawable caixa(int cor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(cor));
        g.setCornerRadius(dp(12));
        return g;
    }
    private TextView texto(String t, int tamanho, int cor) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(tamanho);
        v.setTextColor(getColor(cor));
        return v;
    }
    private Button botao(String t, boolean forte, Runnable r) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setStateListAnimator(null);
        b.setTextColor(getColor(forte ? R.color.botao_texto : R.color.texto));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), caixa(forte ? R.color.botao : R.color.campo), null));
        b.setOnClickListener(v -> r.run());
        return b;
    }
}
