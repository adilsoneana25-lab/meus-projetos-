package br.com.vertice.recorte;

import android.app.Activity;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.webkit.WebView;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Rola o site do começo ao fim, fotografa cada tela e junta. Página longa sai em partes. */
final class PaginaInteira {
    interface Ouvinte {
        void andou(int tela, int total);
        /** cortada = parou antes do fim (limite de tamanho ou pedido da pessoa). */
        void terminou(List<Uri> partes, boolean cortada);
        void falhou(String motivo);
    }
    static final int MAX_TELAS = 30;
    private static final int TELAS_POR_PARTE = 6;

    /** Esconde menus presos na tela, que se repetiriam em cada foto. Deixa os grandes, que são conteúdo. */
    private static final String ESCONDER = "(function(){window.__recorte=window.__recorte||[];"
            + "document.querySelectorAll('body *').forEach(function(e){var p=getComputedStyle(e).position;"
            + "if((p==='fixed'||p==='sticky')&&!e.__rec){var r=e.getBoundingClientRect();"
            + "if(r.height>0&&r.height<innerHeight*0.35&&(p==='fixed'||r.top<=2)){e.__rec=1;"
            + "window.__recorte.push([e,e.getAttribute('style')]);"
            + "e.style.setProperty('transition','none','important');e.style.setProperty('opacity','0','important');}}});})()";
    /** Já carregaram as imagens que aparecem nesta tela? */
    private static final String CARREGOU = "(function(){for(var i=0,a=document.images;i<a.length;i++){var r=a[i].getBoundingClientRect();"
            + "if(r.width>1&&r.bottom>0&&r.top<innerHeight&&r.right>0&&r.left<innerWidth&&!a[i].complete)return false;}return true;})()";
    private static final String DEVOLVER = "(function(){(window.__recorte||[]).forEach(function(a){delete a[0].__rec;"
            + "if(a[1]===null)a[0].removeAttribute('style');else a[0].setAttribute('style',a[1]);});window.__recorte=[];})()";

    private final Activity tela;
    private final WebView w;
    private final String nome;
    private final Handler h;
    private final BooleanSupplier podeSeguir;
    private final Ouvinte ouvinte;
    private final List<Uri> partes = new ArrayList<>();
    private final int inicio;
    private Bitmap parte;
    private int usado, feitoAte, telas;
    private boolean parar;

    PaginaInteira(Activity tela, WebView w, String dominio, Handler h, BooleanSupplier podeSeguir, Ouvinte ouvinte) {
        this.tela = tela; this.w = w; this.h = h; this.podeSeguir = podeSeguir; this.ouvinte = ouvinte;
        nome = Fotos.nome(dominio, "pagina");
        inicio = w.getScrollY();
    }

    void comecar() { w.setVerticalScrollBarEnabled(false); passo(0); }
    void parar() { parar = true; }

    private int altura() { return Math.max(w.getHeight(), Math.round(w.getContentHeight() * w.getScale())); }

    private void passo(int y) {
        if (!podeSeguir.getAsBoolean()) { falhar("Parei o print, porque o site saiu da tela."); return; }
        w.scrollTo(0, y);
        Runnable foto = () -> esperarImagens(SystemClock.elapsedRealtime() + 1500);
        if (y == 0) foto.run();
        else h.postDelayed(() -> { if (podeSeguir.getAsBoolean()) w.evaluateJavascript(ESCONDER, r -> foto.run()); else falhar("Parei o print, porque o site saiu da tela."); }, 80);
    }

    /** Segue assim que as imagens da tela carregam, com uma folga para as animações de entrada. */
    private void esperarImagens(long limite) {
        if (!w.isAttachedToWindow()) { falhar("Parei o print, porque o site saiu da tela."); return; }
        w.evaluateJavascript(CARREGOU, ok -> {
            if ("true".equals(ok) || SystemClock.elapsedRealtime() > limite) h.postDelayed(this::fotografar, 350);
            else h.postDelayed(() -> esperarImagens(limite), 120);
        });
    }

    private void fotografar() {
        if (!podeSeguir.getAsBoolean()) { falhar("Parei o print, porque o site saiu da tela."); return; }
        int y = w.getScrollY(), alto = w.getHeight();
        Fotos.copiar(tela.getWindow(), w, new Rect(0, 0, w.getWidth(), alto), h, fatia -> {
            if (fatia == null) { falhar("O print não saiu. Tente de novo."); return; }
            int pular = Math.max(0, feitoAte - y), novo = alto - pular;
            if (telas > 0 && novo <= 0) { acabar(false); return; } // o site não rolou mais
            try {
                if (parte == null) { parte = Bitmap.createBitmap(fatia.getWidth(), alto * TELAS_POR_PARTE, Bitmap.Config.ARGB_8888); usado = 0; }
            } catch (OutOfMemoryError e) { falhar("Faltou memória para juntar a página. Tente o print de uma imagem."); return; }
            new Canvas(parte).drawBitmap(fatia, new Rect(0, pular, fatia.getWidth(), alto), new Rect(0, usado, fatia.getWidth(), usado + novo), null);
            fatia.recycle();
            usado += novo;
            feitoAte = y + alto;
            telas++;
            int total = altura();
            ouvinte.andou(telas, Math.min(MAX_TELAS, Math.max(telas, (int) Math.ceil(total / (double) alto))));
            boolean fim = feitoAte >= total - 8;
            if (fim || parar || telas >= MAX_TELAS) { acabar(!fim); return; }
            Runnable proxima = () -> passo(Math.min(feitoAte, total - alto));
            if (usado + alto > parte.getHeight()) guardar(proxima); else proxima.run();
        });
    }

    private void guardar(Runnable depois) {
        Bitmap b = Bitmap.createBitmap(parte, 0, 0, parte.getWidth(), usado);
        parte = null;
        Fotos.salvar(tela, b, nome + "_" + (partes.size() + 1), true, h, u -> {
            if (u == null) { falhar("Não consegui salvar o print. Veja se o celular tem espaço livre."); return; }
            partes.add(u);
            depois.run();
        });
    }

    private void acabar(boolean cortada) {
        Runnable fim = () -> { arrumar(); ouvinte.terminou(partes, cortada); };
        if (parte != null && usado > 0) guardar(fim); else fim.run();
    }
    private void falhar(String motivo) { arrumar(); ouvinte.falhou(motivo); }

    private void arrumar() {
        parte = null;
        if (!w.isAttachedToWindow()) return; // a aba foi fechada
        w.evaluateJavascript(DEVOLVER, null);
        w.scrollTo(0, inicio);
        w.setVerticalScrollBarEnabled(true);
    }
}
