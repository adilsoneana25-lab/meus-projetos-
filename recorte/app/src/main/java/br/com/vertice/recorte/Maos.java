package br.com.vertice.recorte;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import java.util.Locale;
import java.util.function.*;
import org.json.*;

/**
 * Mexe no site como uma pessoa: um dedo aparece na tela, toca, digita e rola.
 * Só alcança o que está dentro do Recorte. Não digita em campo de senha nem toca em botão de pagar.
 */
final class Maos {
    interface Ouvinte {
        void passo(String texto);
        /** acao e fazer podem ser null. */
        void falhou(String motivo, String acao, Runnable fazer);
    }

    // ---------- o que roda dentro do site ----------

    private static final String BASE = "(function(){"
            + "function n(s){return(s||'').normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase().replace(/\\s+/g,' ').trim();}"
            + "function todos(r,l){r.querySelectorAll('*').forEach(function(e){l.push(e);if(e.shadowRoot)todos(e.shadowRoot,l);});return l;}"
            + "function g(e,a){return e.getAttribute(a)||'';}"
            + "function vis(e){var r=e.getBoundingClientRect();if(r.width<8||r.height<8)return false;var s=getComputedStyle(e);"
            + "return s.visibility!=='hidden'&&s.display!=='none'&&+s.opacity>0.05&&r.right>4&&r.left<innerWidth-4;}"
            + "function dentro(e){var r=e.getBoundingClientRect(),y=r.top+Math.min(r.height,innerHeight)/2;return y>8&&y<innerHeight-8;}"
            + "function topo(x,y){var e=document.elementFromPoint(x,y);while(e&&e.shadowRoot){var d=e.shadowRoot.elementFromPoint(x,y);if(!d||d===e)break;e=d;}return e;}"
            + "function meio(e){var r=e.getBoundingClientRect(),a=Math.max(0,r.left),b=Math.min(innerWidth,r.right),c=Math.max(0,r.top),d=Math.min(innerHeight,r.bottom);return[(a+b)/2,(c+d)/2];}"
            + "function livre(e){var m=meio(e);for(var k=topo(m[0],m[1]);k;k=k.parentNode||k.host)if(k===e)return true;return false;}"
            + "function resp(t,e){if(!dentro(e)){e.scrollIntoView({block:'center',behavior:'smooth'});return{t:'rolou'};}"
            + "var m=meio(e),v=window.visualViewport||{width:innerWidth,height:innerHeight,offsetLeft:0,offsetTop:0};"
            + "return{t:livre(e)?t:'coberto',x:(m[0]-v.offsetLeft)/v.width,y:(m[1]-v.offsetTop)/v.height};}"
            + "function ativo(){var a=document.activeElement;while(a&&a.shadowRoot&&a.shadowRoot.activeElement)a=a.shadowRoot.activeElement;return a;}"
            + "function escreve(e){return !!e&&!e.readOnly&&!e.disabled&&(e.tagName==='TEXTAREA'||e.tagName==='INPUT'&&/^(text|search|)$/.test(g(e,'type').toLowerCase()));}"
            + "function sinais(e){return n(['type','name','id','placeholder','aria-label','title','class','data-testid'].map(function(a){return g(e,a);}).join(' '));}"
            + "var RX=/busc|pesquis|procur|(^|[^e])search|(^| )q( |$)|query|keyword/;";
    private static final String FIM = "})()";

    /** O campo de busca; se não houver, o botão ou a lupa que abre a busca. */
    private static final String BUSCA = BASE
            + "var a=ativo();if(escreve(a)&&RX.test(sinais(a))&&vis(a))return{t:'pronto'};"
            + "var l=todos(document,[]).filter(vis),c=l.filter(function(e){return escreve(e)&&RX.test(sinais(e)+' '+(e.form?n(g(e.form,'role')+' '+g(e.form,'action')):''));});"
            + "var b=l.filter(function(e){if(!e.matches('a,button,[role=button],label,summary,[onclick]'))return false;var r=e.getBoundingClientRect();"
            + "return r.height<140&&n(e.innerText).length<40&&/busc|pesquis|(^|[^e])search|lupa|procurar/.test(sinais(e)+' '+n(e.innerText)+' '+n(g(e,'href').split('?')[0])+' '+n([].map.call(e.querySelectorAll('svg,img,use,i,title'),function(x){return g(x,'class')+' '+g(x,'alt')+' '+g(x,'aria-label')+' '+g(x,'href')+' '+(x.tagName==='title'?x.textContent:'');}).join(' ')));});"
            + "function bom(e){return dentro(e)&&livre(e);}"
            + "var e=c.find(bom);if(e)return resp('campo',e);e=b.find(bom);if(e)return resp('botao',e);"
            + "e=c[0]||b[0];return e?resp(c[0]?'campo':'botao',e):{t:'nada'};" + FIM;

    /** O link ou botão com o texto pedido. Nome igual ganha; depois, o que começa com ele; depois, o que contém. */
    private static final String ALVO = BASE + "var q=n(%s),m=null,mp=0;"
            + "todos(document,[]).forEach(function(e){if(!e.matches('a,button,input[type=submit],input[type=button],[role=button],[role=link],[role=tab],[role=menuitem],summary,label,[onclick]')||!vis(e))return;"
            + "var im=e.querySelector('img[alt]'),ts=[n(e.innerText),n(g(e,'aria-label')),n(g(e,'title')),n(e.value),im?n(g(im,'alt')):''];"
            + "ts.forEach(function(t){if(!t||t.length>120)return;var p=t===q?1000:t.indexOf(q+' ')===0?600:(' '+t+' ').indexOf(' '+q+' ')>=0?400:q.length>3&&t.indexOf(q)>=0?200:0;"
            + "if(!p)return;p-=t.length;if(dentro(e)&&livre(e))p+=150;if(p>mp){mp=p;m=[e,t];}});});"
            + "if(!m)return{t:'nada'};"
            + "if(/finaliz|pagar|ir para o pagamento|efetuar pagamento|checkout|confirmar (compra|pedido)|comprar agora|(fazer|fechar|concluir|enviar) (o )?pedido|buy now|place order|excluir|apagar conta|deletar/.test(m[1]))return{t:'perigo'};"
            + "return resp('ok',m[0]);" + FIM;

    private static final String FOCO = BASE + "var a=ativo();return escreve(a)?'sim':(a&&g(a,'type').toLowerCase()==='password'?'senha':'nao');" + FIM;
    private static final String LIMPAR = BASE + "var a=ativo();if(escreve(a)&&a.value)a.select();" + FIM;
    private static final String LETRA = BASE + "var a=ativo();if(!escreve(a))return false;return document.execCommand('insertText',false,%s);" + FIM;
    /** Se o site engoliu alguma letra, coloca o texto inteiro de uma vez. */
    private static final String CONFERIR = BASE + "var a=ativo(),q=%s;if(!escreve(a))return false;if(a.value!==q){"
            + "Object.getOwnPropertyDescriptor(a.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype,'value').set.call(a,q);"
            + "a.dispatchEvent(new Event('input',{bubbles:true}));return'mudou';}return true;" + FIM;
    private static final String TEM_TEXTO = BASE + "return n(document.body?document.body.innerText:'').indexOf(n(%s))>=0;" + FIM;
    /** A busca saiu com só um pedaço da palavra? */
    private static final String PELA_METADE = BASE + "var q=n(%s);return todos(document,[]).some(function(e){if(!escreve(e)||!vis(e)||!RX.test(sinais(e)))return false;"
            + "var v=n(e.value);return v&&v!==q&&q.indexOf(v)===0;});" + FIM;
    private static final String ENVIAR = BASE + "var a=ativo();if(escreve(a)&&a.form&&a.value){a.form.requestSubmit?a.form.requestSubmit():a.form.submit();}" + FIM;

    // ---------- o dedo ----------

    static final class Dedo extends View {
        private final Paint cheio = new Paint(Paint.ANTI_ALIAS_FLAG), borda = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp = getResources().getDisplayMetrics().density;
        float x, y, onda = 1;
        boolean apertado;
        Dedo(Context c) {
            super(c);
            cheio.setColor(0x8023211D);
            borda.setColor(Color.WHITE);
            borda.setStyle(Paint.Style.STROKE);
            borda.setStrokeWidth(2.5f * dp);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setVisibility(GONE);
        }
        @Override protected void onDraw(Canvas c) {
            float r = (apertado ? 15 : 19) * dp;
            c.drawCircle(x, y, r, cheio);
            c.drawCircle(x, y, r, borda);
            if (onda < 1) {
                borda.setAlpha((int) (255 * (1 - onda)));
                c.drawCircle(x, y, r + 26 * dp * onda, borda);
                borda.setAlpha(255);
            }
        }
    }

    // ---------- movimentos ----------

    private final Activity tela;
    private final Dedo dedo;
    private final Handler h;
    /** O site que está na tela agora, ou null se o Recorte não estiver aberto. */
    private final Supplier<WebView> site;
    private final Predicate<WebView> carregando;
    private final Ouvinte ouvinte;
    private boolean parado;
    private WebView arrastando;

    Maos(Activity tela, Dedo dedo, Handler h, Supplier<WebView> site, Predicate<WebView> carregando, Ouvinte ouvinte) {
        this.tela = tela; this.dedo = dedo; this.h = h; this.site = site; this.carregando = carregando; this.ouvinte = ouvinte;
    }

    void parar() {
        parado = true;
        if (arrastando != null && arrastando.isAttachedToWindow()) tocar(arrastando, MotionEvent.ACTION_CANCEL, 0, 0, SystemClock.uptimeMillis());
        arrastando = null;
        dedo.setVisibility(View.GONE);
    }

    private void depois(long ms, Runnable r) { h.postDelayed(() -> { if (!parado) r.run(); }, ms); }
    private void falhar(String motivo, String acao, Runnable fazer) { if (!parado) ouvinte.falhou(motivo, acao, fazer); }
    private void falhar(String motivo) { falhar(motivo, null, null); }
    private boolean sumiu(WebView w) {
        if (site.get() == w) return false;
        falhar("Parei, porque o site saiu da tela.");
        return true;
    }

    private void animar(long ms, Consumer<Float> quadro, Runnable fim) {
        long t0 = SystemClock.uptimeMillis();
        new Runnable() {
            @Override public void run() {
                if (parado) return;
                float f = Math.min(1, (SystemClock.uptimeMillis() - t0) / (float) ms);
                quadro.accept(f);
                if (f < 1) h.postDelayed(this, 16); else fim.run();
            }
        }.run();
    }
    private static float suave(float f) { return f * f * (3 - 2 * f); }

    /** Leva o dedo até o ponto (da view) e mostra o toque. Quem chama decide o que o toque faz. */
    private void irE(View v, float vx, float vy, Runnable tocou) {
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        dedo.getLocationInWindow(b);
        float x1 = a[0] - b[0] + vx, y1 = a[1] - b[1] + vy;
        if (dedo.getVisibility() != View.VISIBLE) {
            dedo.x = dedo.getWidth() * 0.75f;
            dedo.y = dedo.getHeight() * 0.6f;
            dedo.setVisibility(View.VISIBLE);
        }
        float x0 = dedo.x, y0 = dedo.y;
        long ms = 250 + Math.round(Math.hypot(x1 - x0, y1 - y0) / dedo.dp * 0.6);
        animar(ms, f -> { dedo.x = x0 + (x1 - x0) * suave(f); dedo.y = y0 + (y1 - y0) * suave(f); dedo.invalidate(); }, () -> {
            dedo.apertado = true;
            dedo.invalidate();
            depois(110, () -> {
                dedo.apertado = false;
                tocou.run();
                animar(260, f -> { dedo.onda = f; dedo.invalidate(); }, () -> { });
            });
        });
    }

    private static void tocar(View w, int acao, float x, float y, long inicio) {
        MotionEvent e = MotionEvent.obtain(inicio, SystemClock.uptimeMillis(), acao, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        w.dispatchTouchEvent(e);
        e.recycle();
    }

    private void tocarNoSite(WebView w, JSONObject p, Runnable fim) {
        float x = (float) p.optDouble("x") * w.getWidth(), y = (float) p.optDouble("y") * w.getHeight();
        irE(w, x, y, () -> {
            if (sumiu(w)) return;
            long t = SystemClock.uptimeMillis();
            tocar(w, MotionEvent.ACTION_DOWN, x, y, t);
            h.postDelayed(() -> { if (w.isAttachedToWindow()) tocar(w, MotionEvent.ACTION_UP, x, y, t); }, 60);
            depois(400, fim);
        });
    }

    private void js(WebView w, String codigo, Consumer<String> r) {
        if (sumiu(w)) return;
        w.evaluateJavascript(codigo, v -> { if (!parado) r.accept(v == null ? "null" : v); });
    }
    private void achar(WebView w, String codigo, Consumer<JSONObject> r) {
        js(w, codigo, v -> {
            JSONObject o;
            try { o = new JSONObject(v); } catch (JSONException e) { o = new JSONObject(); }
            r.accept(o);
        });
    }

    /** Espera o site abrir. Se ele falhar, quem avisa é a tela principal. */
    private void esperarSite(WebView w, Runnable fim) {
        long limite = SystemClock.elapsedRealtime() + 15000;
        depois(700, new Runnable() {
            @Override public void run() {
                if (sumiu(w)) return;
                if (carregando.test(w) && SystemClock.elapsedRealtime() < limite) depois(250, this);
                else depois(500, fim);
            }
        });
    }

    // ---------- pedidos ----------

    /** Digita o endereço no campo do Recorte e toca em Enviar. abrir devolve false se não deu. */
    void entrar(EditText campo, View enviar, String endereco, BooleanSupplier abrir, Runnable fim) {
        ouvinte.passo("Digitando " + endereco);
        campo.setText("");
        irE(campo, campo.getWidth() * 0.4f, campo.getHeight() / 2f, () -> letra(endereco, 1, campo::setText, () ->
                depois(300, () -> irE(enviar, enviar.getWidth() / 2f, enviar.getHeight() / 2f, () -> {
                    campo.setText("");
                    if (!abrir.getAsBoolean()) return;
                    ouvinte.passo("Abrindo " + endereco);
                    depois(50, () -> { WebView w = site.get(); if (w != null) esperarSite(w, fim); });
                }))));
    }
    private void letra(String t, int ate, Consumer<String> por, Runnable fim) {
        por.accept(t.substring(0, ate));
        depois(70, () -> { if (ate < t.length()) letra(t, ate + 1, por, fim); else fim.run(); });
    }

    void procurar(String termo, Runnable noGoogle, Runnable fim) {
        ouvinte.passo("Procurando a busca do site");
        WebView w = site.get();
        esperarSite(w, () -> acharBusca(w, termo, 0, SystemClock.elapsedRealtime() + 6000, noGoogle, fim));
    }

    private void acharBusca(WebView w, String termo, int toques, long limite, Runnable noGoogle, Runnable fim) {
        achar(w, BUSCA, p -> {
            String t = p.optString("t", "nada");
            Runnable deNovo = () -> acharBusca(w, termo, toques, limite, noGoogle, fim);
            // Alguns sites trocam o campo por outro na hora do toque. Se isso acontecer no meio, procura de novo.
            Runnable outraVez = toques < 4 ? () -> acharBusca(w, termo, toques + 1, SystemClock.elapsedRealtime() + 3000, noGoogle, fim) : null;
            if (t.equals("pronto")) digitar(w, termo, outraVez, fim);
            else if ((t.equals("campo") || t.equals("botao")) && toques < 4)
                tocarNoSite(w, p, () -> depois(t.equals("botao") ? 800 : 700, () ->
                        js(w, FOCO, f -> {
                            if (f.equals("\"sim\"") || outraVez == null) digitar(w, termo, outraVez, fim);
                            else outraVez.run();
                        })));
            else if (SystemClock.elapsedRealtime() < limite && toques < 4) depois(t.equals("rolou") ? 700 : 400, deNovo);
            else if (t.equals("coberto")) falhar("Tem um aviso na frente do site, talvez o de cookies. Feche ele e peça de novo.");
            else if (carregando.test(w)) falhar("O site está demorando para carregar. Espere um pouco e peça de novo.");
            else falhar("Não achei a busca neste site.", "Usar o Google", noGoogle);
        });
    }

    private void digitar(WebView w, String termo, Runnable outraVez, Runnable fim) {
        ouvinte.passo("Digitando “" + termo + "”");
        js(w, LIMPAR, x -> letraNoSite(w, termo, 0, () -> conferir(w, termo, 0, () -> {
            if (outraVez != null) outraVez.run(); else falhar("Não consegui digitar na busca deste site.");
        }, () -> {
            if (sumiu(w)) return;
            String antes = String.valueOf(w.getUrl());
            w.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            w.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
            depois(1500, () -> {
                if (sumiu(w)) return;
                if (antes.equals(w.getUrl()) && !carregando.test(w)) w.evaluateJavascript(ENVIAR, null);
                tela.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(w.getWindowToken(), 0);
                esperarSite(w, () -> js(w, String.format(Locale.ROOT, PELA_METADE, JSONObject.quote(termo)), m -> {
                    if (m.equals("true") && outraVez != null) outraVez.run();
                    else esperarResultado(w, termo, SystemClock.elapsedRealtime() + 8000, fim);
                }));
            });
        })));
    }

    /** Antes de rolar, espera a palavra aparecer no texto da página, sinal de que o resultado chegou. */
    private void esperarResultado(WebView w, String termo, long limite, Runnable fim) {
        js(w, String.format(Locale.ROOT, TEM_TEXTO, JSONObject.quote(termo)), t -> {
            if (t.equals("true") || SystemClock.elapsedRealtime() > limite) depois(900, fim);
            else depois(400, () -> esperarResultado(w, termo, limite, fim));
        });
    }

    /** Alguns sites já buscam enquanto a pessoa digita e apagam letras. Só segue quando a palavra fica inteira. */
    private void conferir(WebView w, String termo, int vez, Runnable perdeu, Runnable certo) {
        depois(vez == 0 ? 300 : 800, () -> js(w, String.format(Locale.ROOT, CONFERIR, JSONObject.quote(termo)), ok -> {
            if (ok.equals("true") && vez > 0) certo.run();
            else if (ok.equals("false") || vez > 5) perdeu.run();
            else conferir(w, termo, vez + 1, perdeu, certo);
        }));
    }
    private void letraNoSite(WebView w, String t, int i, Runnable fim) {
        if (i >= t.length()) { fim.run(); return; }
        int f = t.offsetByCodePoints(i, 1);
        js(w, String.format(Locale.ROOT, LETRA, JSONObject.quote(t.substring(i, f))), ok -> {
            if (ok.equals("true")) depois(70, () -> letraNoSite(w, t, f, fim)); else fim.run(); // perdeu o campo: quem confere é o CONFERIR
        });
    }

    void tocarEm(String texto, Runnable fim) {
        ouvinte.passo("Procurando “" + texto + "”");
        WebView w = site.get();
        esperarSite(w, () -> acharAlvo(w, texto, 0, fim));
    }
    private void acharAlvo(WebView w, String texto, int vez, Runnable fim) {
        achar(w, String.format(Locale.ROOT, ALVO, JSONObject.quote(texto)), p -> {
            String t = p.optString("t", "nada");
            if (t.equals("ok")) { ouvinte.passo("Tocando em “" + texto + "”"); tocarNoSite(w, p, () -> esperarSite(w, fim)); }
            else if (t.equals("perigo")) falhar("Nesse botão eu não toco, porque ele paga, confirma ou apaga. Toque você.");
            else if (vez < 5 || carregando.test(w) && vez < 20) depois(t.equals("rolou") ? 800 : 400, () -> acharAlvo(w, texto, vez + 1, fim));
            else if (t.equals("coberto")) falhar("Tem um aviso na frente de “" + texto + "”. Feche ele e peça de novo.");
            else falhar(carregando.test(w) ? "O site está demorando para carregar. Espere um pouco e peça de novo." : "Não achei “" + texto + "” nesta página.");
        });
    }

    /** alvo: null = um pouco para baixo; "cima", "fim" ou "topo". */
    void rolar(String alvo, Runnable fim) {
        boolean paraCima = "cima".equals(alvo) || "topo".equals(alvo), tudo = "fim".equals(alvo) || "topo".equals(alvo);
        ouvinte.passo(paraCima ? "Subindo a página" : "Rolando a página");
        WebView w = site.get();
        esperarSite(w, () -> arrastar(w, paraCima, tudo, 1, fim));
    }
    private void arrastar(WebView w, boolean paraCima, boolean tudo, int vez, Runnable fim) {
        if (sumiu(w)) return;
        float x = w.getWidth() * 0.6f, a = w.getHeight() * (paraCima ? 0.28f : 0.74f), b = w.getHeight() * (paraCima ? 0.74f : 0.28f);
        int[] p = new int[2], q = new int[2];
        w.getLocationInWindow(p);
        dedo.getLocationInWindow(q);
        float dx = p[0] - q[0], dy = p[1] - q[1];
        if (dedo.getVisibility() != View.VISIBLE) { dedo.x = dx + x; dedo.y = dy + a; dedo.setVisibility(View.VISIBLE); }
        float x0 = dedo.x, y0 = dedo.y;
        animar(tudo ? 160 : 260, f -> { dedo.x = x0 + (dx + x - x0) * suave(f); dedo.y = y0 + (dy + a - y0) * suave(f); dedo.invalidate(); }, () -> {
            if (sumiu(w)) return;
            long t = SystemClock.uptimeMillis();
            arrastando = w;
            dedo.apertado = true;
            tocar(w, MotionEvent.ACTION_DOWN, x, a, t);
            animar(tudo ? 260 : 750, f -> {
                float y = a + (b - a) * suave(f);
                dedo.y = dy + y;
                dedo.invalidate();
                if (w.isAttachedToWindow()) tocar(w, MotionEvent.ACTION_MOVE, x, y, t);
            }, () -> {
                if (w.isAttachedToWindow()) tocar(w, MotionEvent.ACTION_UP, x, b, t);
                arrastando = null;
                dedo.apertado = false;
                dedo.invalidate();
                boolean chegou = vez >= 2 && !w.canScrollVertically(paraCima ? -1 : 1);
                if (vez >= (tudo ? 30 : 2) || chegou) depois(500, fim);
                else depois(tudo ? 200 : 700, () -> arrastar(w, paraCima, tudo, vez + 1, fim));
            });
        });
    }

    void voltar(Runnable fim) {
        WebView w = site.get();
        if (!w.canGoBack()) { falhar("Não tem página anterior."); return; }
        ouvinte.passo("Voltando");
        w.goBack();
        esperarSite(w, fim);
    }
}
