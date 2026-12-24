package br.com.vertice.testechrome;

import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

/** Botão por cima do Chrome. Tocou, abre o campo para digitar o comando. */
final class PainelFlutuante {
    private final ServicoChrome s;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private View atual;
    private boolean visivel, trabalhando, aberto;
    private TextView recado;

    PainelFlutuante(ServicoChrome s) { this.s = s; wm = s.getSystemService(WindowManager.class); }

    void mostrar(boolean sim) { h.post(() -> { if (visivel != sim) { visivel = sim; aberto = false; desenhar(); } }); }
    void trabalhando(boolean sim) { h.post(() -> { if (sim) tirarRecado(); trabalhando = sim; visivel = true; aberto = false; desenhar(); }); }
    void esconderParaFoto(boolean sim) { h.post(() -> { if (atual != null) atual.setVisibility(sim ? View.INVISIBLE : View.VISIBLE); }); }

    void avisar(String t) {
        h.post(() -> {
            tirarRecado();
            recado = Visual.texto(s, t, 15, R.color.botao_texto);
            recado.setBackground(Visual.caixa(s, R.color.botao, 12));
            int p = Visual.dp(s, 16);
            recado.setPadding(p, p, p, p);
            recado.setOnClickListener(v -> tirarRecado());
            WindowManager.LayoutParams l = janela(-1, false);
            l.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            l.y = Visual.dp(s, 24);
            l.width = s.getResources().getDisplayMetrics().widthPixels - Visual.dp(s, 32);
            wm.addView(recado, l);
            View este = recado;
            h.postDelayed(() -> { if (recado == este) tirarRecado(); }, 5000);
        });
    }
    private void tirarRecado() { if (recado != null) { wm.removeView(recado); recado = null; } }

    private WindowManager.LayoutParams janela(int largura, boolean digita) {
        int f = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        if (!digita) f |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(largura, -2,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, f, PixelFormat.TRANSLUCENT);
        l.setTitle("Assistente");
        return l;
    }

    private void desenhar() {
        if (atual != null) { wm.removeView(atual); atual = null; }
        if (!visivel) return;
        WindowManager.LayoutParams l;
        if (aberto && !trabalhando) {
            atual = painel();
            l = janela(-1, true);
            l.gravity = Gravity.TOP;
            l.y = Visual.dp(s, 72);
        } else {
            atual = Visual.botao(s, trabalhando ? "Parar" : "Pedir", true, trabalhando ? s::pararAgora : this::abrir);
            l = janela(-2, false);
            l.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            l.x = Visual.dp(s, 8);
        }
        wm.addView(atual, l);
    }
    private void abrir() { tirarRecado(); aberto = true; desenhar(); }
    private void fechar() { aberto = false; desenhar(); }

    private View painel() {
        LinearLayout c = new LinearLayout(s) {
            @Override public boolean dispatchKeyEvent(KeyEvent k) {
                if (k.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(k);
                if (k.getAction() == KeyEvent.ACTION_UP) h.post(PainelFlutuante.this::fechar);
                return true;
            }
        };
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Visual.caixa(s, R.color.fundo, 16));
        int p = Visual.dp(s, 12);
        c.setPadding(p, p, p, p);
        EditText e = Visual.campo(s, s::executar);
        c.addView(e, Visual.largura(s, 0));
        LinearLayout linha = new LinearLayout(s);
        String[][] botoes = {{"Tirar print", "print"}, {"Fechar site", "fecha"}};
        for (String[] b : botoes) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMarginEnd(Visual.dp(s, 8));
            linha.addView(Visual.botao(s, b[0], false, () -> s.executar(b[1])), lp);
        }
        linha.addView(Visual.botao(s, "Enviar", true, () -> {
            String t = e.getText().toString().trim();
            if (!t.isEmpty()) s.executar(t);
        }), new LinearLayout.LayoutParams(0, -2, 0.8f));
        c.addView(linha, Visual.largura(s, 8));
        c.setOnTouchListener((v, ev) -> { if (ev.getAction() == MotionEvent.ACTION_OUTSIDE) fechar(); return false; });
        e.requestFocus();
        h.postDelayed(() -> s.getSystemService(InputMethodManager.class).showSoftInput(e, 0), 250);
        return c;
    }
}
