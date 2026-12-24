package br.com.vertice.testechrome;

import android.content.Context;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.function.Consumer;

/** Peças de tela usadas no app e no painel flutuante. */
final class Visual {
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable caixa(Context c, int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c.getColor(cor));
        g.setCornerRadius(dp(c, raio));
        return g;
    }
    static TextView texto(Context c, String t, int tamanho, int cor) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(tamanho);
        v.setTextColor(c.getColor(cor));
        v.setLineSpacing(0, 1.2f);
        return v;
    }
    static Button botao(Context c, String t, boolean forte, Runnable r) {
        Button b = new Button(c);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setMinHeight(dp(c, 48));
        b.setStateListAnimator(null);
        b.setTextColor(c.getColor(forte ? R.color.botao_texto : R.color.texto));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888),
                caixa(c, forte ? R.color.botao : R.color.campo, 12), null));
        b.setOnClickListener(v -> r.run());
        return b;
    }
    static EditText campo(Context c, Consumer<String> enviar) {
        EditText e = new EditText(c);
        e.setHint("Ex.: abre apple e natura");
        e.setSingleLine(true);
        e.setTextSize(16);
        e.setTextColor(c.getColor(R.color.texto));
        e.setHintTextColor(c.getColor(R.color.apoio));
        e.setBackground(caixa(c, R.color.campo, 12));
        e.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        e.setMinHeight(dp(c, 52));
        e.setGravity(Gravity.CENTER_VERTICAL);
        e.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setOnEditorActionListener((v, acao, tecla) -> {
            if (tecla != null && tecla.getAction() != android.view.KeyEvent.ACTION_DOWN) return true;
            String t = e.getText().toString().trim();
            if (!t.isEmpty()) enviar.accept(t);
            return true;
        });
        return e;
    }
    static LinearLayout.LayoutParams largura(Context c, int acima) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, acima);
        return p;
    }
}
