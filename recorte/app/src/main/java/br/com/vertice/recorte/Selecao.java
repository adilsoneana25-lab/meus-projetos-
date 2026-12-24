package br.com.vertice.recorte;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.webkit.WebView;
import java.util.function.Consumer;
import org.json.JSONArray;

/** Camada escura por cima do site: toque na imagem para marcar, puxe os cantos para ajustar, arraste fora para rolar. */
@SuppressLint("ViewConstructor")
final class Selecao extends View {
    /** Acha a imagem no ponto tocado (0 a 1 da tela) e devolve o contorno, já cortado pelo que aparece dela. */
    private static final String ACHAR = "(function(fx,fy){"
            + "var v=window.visualViewport||{width:innerWidth,height:innerHeight,offsetLeft:0,offsetTop:0};"
            + "var x=fx*v.width+v.offsetLeft,y=fy*v.height+v.offsetTop;"
            + "function r(e){var a=e.getBoundingClientRect(),q={l:a.left,t:a.top,r:a.right,b:a.bottom};"
            + "for(var p=e.parentElement;p&&p!==document.body&&p!==document.documentElement;p=p.parentElement){"
            + "if(getComputedStyle(p).overflow!=='visible'){var c=p.getBoundingClientRect();"
            + "q.l=Math.max(q.l,c.left);q.t=Math.max(q.t,c.top);q.r=Math.min(q.r,c.right);q.b=Math.min(q.b,c.bottom);}}return q;}"
            + "function ok(q){return q.r-q.l>=32&&q.b-q.t>=32&&x>=q.l&&x<=q.r&&y>=q.t&&y<=q.b;}"
            + "function img(e){return /^(img|video|canvas|svg)$/i.test(e.tagName)||/url\\(/.test(getComputedStyle(e).backgroundImage);}"
            + "var m=null,es=document.elementsFromPoint(x,y);"
            + "for(var i=0;i<es.length&&!m;i++){if(es[i]!==document.body&&es[i]!==document.documentElement&&img(es[i])){var q=r(es[i]);if(ok(q))m=q;}}"
            + "if(!m){var menor=1e12;document.querySelectorAll('img,video,canvas,svg').forEach(function(e){"
            + "var s=getComputedStyle(e);if(s.visibility==='hidden'||s.opacity==='0')return;"
            + "var q=r(e),a=(q.r-q.l)*(q.b-q.t);if(ok(q)&&a<menor){menor=a;m=q;}});}"
            + "if(!m)return null;function n(k,o,t){return Math.min(1,Math.max(0,(k-o)/t));}"
            + "return [n(m.l,v.offsetLeft,v.width),n(m.t,v.offsetTop,v.height),n(m.r,v.offsetLeft,v.width),n(m.b,v.offsetTop,v.height)];"
            + "})(%f,%f)";

    private final WebView site;
    /** true = contorno achado; false = precisou de uma caixa para ajustar; null = nada marcado. */
    private final Consumer<Boolean> mudou;
    private final Paint escuro = new Paint(), borda = new Paint(Paint.ANTI_ALIAS_FLAG), ponto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp = getResources().getDisplayMetrics().density;
    private final int folga = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private RectF sel;
    private int canto = -1; // 0..3 = cantos, 4 = mover, -1 = fora
    private float x0, y0, ux, uy;
    private boolean rolando;

    Selecao(Context c, WebView site, Consumer<Boolean> mudou) {
        super(c);
        this.site = site;
        this.mudou = mudou;
        escuro.setColor(0x80000000);
        borda.setColor(Color.WHITE);
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(2 * dp);
        ponto.setColor(Color.WHITE);
        ponto.setShadowLayer(3 * dp, 0, 0, 0x99000000);
        setContentDescription("Toque na imagem que você quer salvar");
    }

    Rect area() {
        Rect r = new Rect();
        sel.round(r);
        return r.intersect(0, 0, getWidth(), getHeight()) ? r : null;
    }

    boolean vazia() { return sel == null; }
    void limpar() { marcar(null, null); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (sel != null && ow > 0) marcar(null, null); }

    private void marcar(RectF r, Boolean achou) { sel = r; invalidate(); mudou.accept(achou); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (sel == null) { c.drawRect(0, 0, w, h, escuro); return; }
        c.drawRect(0, 0, w, sel.top, escuro);
        c.drawRect(0, sel.bottom, w, h, escuro);
        c.drawRect(0, sel.top, sel.left, sel.bottom, escuro);
        c.drawRect(sel.right, sel.top, w, sel.bottom, escuro);
        c.drawRect(sel, borda);
        for (int i = 0; i < 4; i++) c.drawCircle(cx(i), cy(i), 9 * dp, ponto);
    }
    private float cx(int i) { return i % 2 == 0 ? sel.left : sel.right; }
    private float cy(int i) { return i < 2 ? sel.top : sel.bottom; }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = ux = x; y0 = uy = y; rolando = false; canto = -1;
                if (sel != null) {
                    float melhor = 32 * dp;
                    for (int i = 0; i < 4; i++) {
                        float d = (float) Math.hypot(x - cx(i), y - cy(i));
                        if (d < melhor) { melhor = d; canto = i; }
                    }
                    if (canto < 0 && sel.contains(x, y)) canto = 4;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (canto >= 0 && sel != null) ajustar(x - ux, y - uy);
                else if (rolando) site.dispatchTouchEvent(e);
                else if (Math.hypot(x - x0, y - y0) > folga) {
                    rolando = true; // arrastou fora da marca: rola o site
                    if (sel != null) marcar(null, null);
                    MotionEvent d = MotionEvent.obtain(e.getDownTime(), e.getDownTime(), MotionEvent.ACTION_DOWN, x0, y0, 0);
                    site.dispatchTouchEvent(d);
                    d.recycle();
                    site.dispatchTouchEvent(e);
                }
                ux = x; uy = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (rolando) site.dispatchTouchEvent(e);
                else if (Math.hypot(x - x0, y - y0) <= folga && (canto < 0 || canto == 4)) procurar(x, y);
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (rolando) site.dispatchTouchEvent(e);
                return true;
            default:
                return true;
        }
    }

    private void ajustar(float dx, float dy) {
        float min = 40 * dp, w = getWidth(), h = getHeight();
        if (canto == 4) {
            dx = Math.max(-sel.left, Math.min(w - sel.right, dx));
            dy = Math.max(-sel.top, Math.min(h - sel.bottom, dy));
            sel.offset(dx, dy);
        } else {
            if (canto % 2 == 0) sel.left = Math.max(0, Math.min(sel.right - min, sel.left + dx));
            else sel.right = Math.min(w, Math.max(sel.left + min, sel.right + dx));
            if (canto < 2) sel.top = Math.max(0, Math.min(sel.bottom - min, sel.top + dy));
            else sel.bottom = Math.min(h, Math.max(sel.top + min, sel.bottom + dy));
        }
        invalidate();
    }

    private void procurar(float x, float y) {
        site.evaluateJavascript(String.format(java.util.Locale.ROOT, ACHAR, x / getWidth(), y / getHeight()), json -> {
            if (!isAttachedToWindow()) return;
            float w = getWidth(), h = getHeight();
            try {
                JSONArray a = new JSONArray(json);
                RectF r = new RectF((float) a.getDouble(0) * w, (float) a.getDouble(1) * h, (float) a.getDouble(2) * w, (float) a.getDouble(3) * h);
                if (r.width() >= 24 * dp && r.height() >= 24 * dp) { marcar(r, true); return; }
            } catch (org.json.JSONException | RuntimeException e) { /* sem imagem ali: segue para a caixa */ }
            float mw = w * 0.35f, mh = Math.min(w * 0.3f, h * 0.3f);
            RectF r = new RectF(x - mw, y - mh, x + mw, y + mh);
            r.offset(Math.max(0, -r.left) + Math.min(0, w - r.right), Math.max(0, -r.top) + Math.min(0, h - r.bottom));
            marcar(r, false);
        });
    }
}
