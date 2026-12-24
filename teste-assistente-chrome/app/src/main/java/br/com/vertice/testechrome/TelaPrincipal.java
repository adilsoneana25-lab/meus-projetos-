package br.com.vertice.testechrome;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class TelaPrincipal extends Activity {
    private Registro registro;
    private LinearLayout corpo;
    private TextView abertos, relatorio;
    private Boolean desenhadoLigado;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        registro = new Registro(this);
        corpo = new LinearLayout(this);
        corpo.setOrientation(LinearLayout.VERTICAL);
        ScrollView rolar = new ScrollView(this);
        rolar.addView(corpo);
        rolar.setOnApplyWindowInsetsListener((v, i) -> {
            android.graphics.Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(0, s.top, 0, s.bottom);
            return i;
        });
        int m = Visual.dp(this, 20);
        corpo.setPadding(m, m, m, m);
        setContentView(rolar);
    }

    @Override protected void onResume() {
        super.onResume();
        Registro.aoMudar = () -> runOnUiThread(this::atualizar);
        desenhadoLigado = null;
        atualizar();
        corpo.postDelayed(this::atualizar, 800);
    }
    @Override protected void onPause() { super.onPause(); Registro.aoMudar = null; }

    private void atualizar() {
        boolean ligado = ServicoChrome.ativo != null;
        if (desenhadoLigado == null || desenhadoLigado != ligado) { desenhadoLigado = ligado; montar(ligado); }
        StringBuilder t = new StringBuilder();
        for (Registro.Site s : registro.sites()) t.append(s.dominio).append('\n');
        abertos.setText(t.length() == 0 ? "Nenhum ainda. Cabem até 3." : t.toString().trim());
        String r = registro.relatorio();
        relatorio.setText(r.isEmpty() ? "O resultado de cada pedido aparece aqui." : r.trim());
    }

    private void montar(boolean ligado) {
        corpo.removeAllViews();
        titulo("Teste do assistente no Chrome", 24, 0);
        if (ligado) {
            EditText campo = Visual.campo(this, this::enviar);
            corpo.addView(campo, Visual.largura(this, 16));
            corpo.addView(Visual.botao(this, "Enviar pedido", true, () -> enviar(campo.getText().toString().trim())), Visual.largura(this, 8));
            corpo.addView(Visual.texto(this, "Você pode escrever: abre apple.com e natura.com.br, tira print da natura, fecha a natura.\n\n"
                    + "Para falar em vez de digitar, use o microfone do teclado.", 15, R.color.apoio), Visual.largura(this, 12));
            campo.requestFocus();
        } else {
            corpo.addView(Visual.texto(this, "Falta ligar a permissão de acessibilidade.\n\n"
                    + "1. Toque em Ligar permissão, entre em Apps baixados e ligue o Teste Assistente Chrome.\n\n"
                    + "2. Se o Android disser que a configuração é restrita, volte aqui, toque em Liberar app, abra os três pontinhos no alto da tela "
                    + "e escolha Permitir configurações restritas. Depois repita o passo 1.", 16, R.color.texto), Visual.largura(this, 16));
            corpo.addView(Visual.botao(this, "Ligar permissão", true, () ->
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), Visual.largura(this, 16));
            corpo.addView(Visual.botao(this, "Liberar app", false, () ->
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))), Visual.largura(this, 8));
        }
        titulo("Sites abertos por este app", 18, 28);
        abertos = Visual.texto(this, "", 16, R.color.texto);
        corpo.addView(abertos, Visual.largura(this, 8));
        corpo.addView(Visual.botao(this, "Limpar esta lista", false, registro::esquecerSites), Visual.largura(this, 12));
        titulo("Relatório do teste", 18, 28);
        relatorio = Visual.texto(this, "", 14, R.color.apoio);
        relatorio.setTextIsSelectable(true);
        corpo.addView(relatorio, Visual.largura(this, 8));
        corpo.addView(Visual.botao(this, "Copiar relatório", false, () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Relatório", registro.relatorio()));
            Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
        }), Visual.largura(this, 12));
        corpo.addView(Visual.botao(this, "Apagar relatório", false, registro::apagarRelatorio), Visual.largura(this, 8));
    }

    private void titulo(String t, int tamanho, int acima) {
        TextView v = Visual.texto(this, t, tamanho, R.color.texto);
        v.setTypeface(null, android.graphics.Typeface.BOLD);
        corpo.addView(v, Visual.largura(this, acima));
    }

    private void enviar(String texto) {
        ServicoChrome s = ServicoChrome.ativo;
        if (s != null && !texto.isEmpty()) s.executar(texto);
    }
}
