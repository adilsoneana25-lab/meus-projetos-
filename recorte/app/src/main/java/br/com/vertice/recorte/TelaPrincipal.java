package br.com.vertice.recorte;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ResolveInfo;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;

public class TelaPrincipal extends Activity {
    private static final int VOZ = 1, MICROFONE = 2;
    private enum Estado { CARREGANDO, PRONTA, FALHOU }

    private final Abas abas = new Abas();
    private final Map<Abas.Aba, WebView> paginas = new HashMap<>();
    private final Map<WebView, Estado> estados = new HashMap<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean ocupado, aberto;
    private Selecao selecao;
    private Abas.Aba selecaoAba;
    private LinearLayout baixo, escolha;
    private TextView escolhaTexto;
    private Button salvarImagem, sairEscolha;
    private Runnable aoConcluir;
    private Uri ultimaImagem;
    private int imagensSalvas;
    private Button enviar;
    private Maos maos;
    private Voz voz;
    private Ponte ponte;
    /** Pediu uma pasta sem dizer o nome: o próximo pedido é o nome. */
    private Pasta semNome;
    private AlertDialog passos;
    /** O último pedido veio falado, então a resposta também é falada. */
    private boolean falado;
    private ImageButton mic;
    private Button ligarVoz;
    private Maos.Dedo dedo;
    private View trava;
    private String pedido;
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

        baixo = new LinearLayout(this);
        baixo.setGravity(Gravity.CENTER_VERTICAL);
        baixo.setPadding(dp(12), dp(8), dp(12), dp(8));
        campo = new EditText(this);
        campo.setHint("Ex.: abre apple e natura");
        campo.setSingleLine(true);
        campo.setTextSize(16);
        campo.setTextColor(getColor(R.color.texto));
        campo.setHintTextColor(getColor(R.color.apoio));
        campo.setBackground(null);
        campo.setPadding(dp(16), 0, 0, 0);
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) { rotuloEnviar(); }
        });
        campo.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        campo.setOnEditorActionListener((v, acao, tecla) -> {
            if (tecla == null || tecla.getAction() == KeyEvent.ACTION_DOWN) enviar();
            return true;
        });
        LinearLayout moldura = new LinearLayout(this);
        moldura.setBackground(caixa(R.color.campo));
        moldura.addView(campo, new LinearLayout.LayoutParams(0, -1, 1));
        mic = new ImageButton(this);
        mic.setImageResource(R.drawable.microfone);
        mic.setContentDescription("Falar o pedido");
        mic.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), null, caixa(R.color.campo)));
        mic.setOnClickListener(v -> ouvir());
        mic.setOnLongClickListener(v -> { trocarAssistente(); return true; });
        moldura.addView(mic, new LinearLayout.LayoutParams(dp(52), -1));
        baixo.addView(moldura, new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams le = new LinearLayout.LayoutParams(-2, dp(52));
        le.setMarginStart(dp(8));
        enviar = botao("Enviar", true, () -> {
            if (ocupado) espere(); else if (querPrint()) { falado = false; executar("print"); } else enviar();
        });
        enviar.setMinWidth(dp(92));
        baixo.addView(enviar, le);
        raiz.addView(baixo, new LinearLayout.LayoutParams(-1, -2));
        escolha = barraEscolha();
        raiz.addView(escolha, new LinearLayout.LayoutParams(-1, -2));

        raiz.setOnApplyWindowInsetsListener((v, i) -> {
            Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(s.left, s.top, s.right, s.bottom);
            return WindowInsets.CONSUMED;
        });
        FrameLayout tudo = new FrameLayout(this);
        tudo.addView(raiz, new FrameLayout.LayoutParams(-1, -1));
        dedo = new Maos.Dedo(this);
        tudo.addView(dedo, new FrameLayout.LayoutParams(-1, -1));
        setContentView(tudo);
        restaurar();
        desenhar();
        ponte = new Ponte(getSharedPreferences("drive", MODE_PRIVATE), h);
        prepararVoz();
    }

    private View telaVazia() {
        LinearLayout c = coluna();
        c.setPadding(dp(20), dp(24), dp(20), dp(24));
        TextView t = texto("Abra até 3 sites de referência", 24, R.color.texto);
        t.setTypeface(null, Typeface.BOLD);
        c.addView(t);
        TextView s = texto("Digite o pedido lá embaixo ou toque no microfone e fale. Para testar, toque num exemplo:", 16, R.color.apoio);
        s.setPadding(0, dp(8), 0, dp(12));
        c.addView(s);
        for (String e : new String[]{"abre apple e natura", "entra na natura e procura perfume", "pesquisa sites de confeitaria", "abre awwwards e tira print", "abre o waze"}) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(52));
            l.topMargin = dp(8);
            Button b = botao(e, false, () -> executar(e));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            c.addView(b, l);
        }
        TextView v = texto("Para chamar pela voz, com o Recorte aberto:", 16, R.color.apoio);
        v.setPadding(0, dp(24), 0, 0);
        c.addView(v);
        ligarVoz = botao("", false, this::trocarAssistente);
        ligarVoz.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(-1, dp(52));
        lv.topMargin = dp(8);
        c.addView(ligarVoz, lv);
        ScrollView r = new ScrollView(this);
        r.addView(c);
        return r;
    }

    // ---------- comandos ----------

    private void enviar() {
        String t = campo.getText().toString().trim();
        if (t.isEmpty()) return;
        falado = false;
        campo.clearFocus();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(campo.getWindowToken(), 0);
        executar(t);
    }

    /** Com o campo vazio e um site aberto, o botão da direita tira print. */
    private boolean querPrint() { return campo.getText().toString().trim().isEmpty() && abas.atual != null; }
    private void rotuloEnviar() { if (enviar != null) enviar.setText(querPrint() ? "Print" : "Enviar"); }

    // ---------- voz ----------

    /** Usa a tela de voz do próprio Android, então o Recorte não precisa da permissão de microfone. */
    private void ouvir() {
        if (ocupado) { espere(); return; }
        if (voz.ligada()) { voz.atender(); return; }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga, por exemplo: abre Apple e Natura");
        try { startActivityForResult(i, VOZ); }
        catch (ActivityNotFoundException e) { avisar("Este celular não tem reconhecimento de voz ligado. Instale ou ative o app Google."); }
    }

    @Override protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != VOZ || resultado != RESULT_OK || dados == null) return;
        List<String> falas = dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (falas == null || falas.isEmpty()) return;
        campo.setText(falas.get(0)); // fica no campo se der errado, para corrigir na mão
        Toast.makeText(this, "Ouvi: " + falas.get(0), Toast.LENGTH_SHORT).show();
        falado = true;
        executar(falas.get(0));
    }

    // ---------- ok assistente ----------

    private void prepararVoz() {
        voz = new Voz(this, h, new Voz.Ouvinte() {
            @Override public void chamou(String pedido) {
                falado = true;
                if (pedido.isEmpty()) { voz.atender(); voz.dizer("Pode falar."); } else pedidoFalado(pedido);
            }
            @Override public void pediu(String pedido) { falado = true; pedidoFalado(pedido); }
            @Override public void ouvindo(boolean atendendo, String parcial) { campo.setHint(parcial != null ? parcial : atendendo ? "Escutando…" : "Diga: ok assistente"); }
            @Override public void naoOuviu() { voz.dizer("Não ouvi nada. Me chame de novo."); }
            @Override public void desligou(String motivo) { guardarVoz(false); avisar(motivo); }
        });
        boolean sim = getPreferences(MODE_PRIVATE).getBoolean("voz", false) && podeOuvir();
        if (sim) voz.ligar();
        rotuloVoz();
    }
    private boolean podeOuvir() { return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED; }

    private void pedidoFalado(String p) {
        if (Assistente.ehParar(p)) { if (maos != null) pararMaos(); else voz.dizer("Certo."); return; }
        if (!ocupado) campo.setText(p); // fica no campo se der errado, para corrigir na mão
        executar(p);
    }

    private void trocarAssistente() {
        if (voz.ligada()) { voz.desligar(); guardarVoz(false); falado = false; avisar("Assistente desligado. O microfone parou de escutar."); }
        else if (podeOuvir()) ligarAssistente();
        else requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MICROFONE);
    }
    private void ligarAssistente() {
        voz.ligar();
        if (!voz.ligada()) return;
        guardarVoz(true);
        falado = true;
        avisar("Assistente ligado. Diga: ok assistente, abre a Natura.");
    }
    @Override public void onRequestPermissionsResult(int pedidoN, String[] p, int[] r) {
        super.onRequestPermissionsResult(pedidoN, p, r);
        if (pedidoN != MICROFONE) return;
        if (podeOuvir()) ligarAssistente();
        else avisar("Sem o microfone eu não escuto o “ok assistente”. Se mudar de ideia, libere em Ajustes, Apps, Recorte, Permissões.");
    }
    private void guardarVoz(boolean sim) { getPreferences(MODE_PRIVATE).edit().putBoolean("voz", sim).apply(); rotuloVoz(); }
    private void rotuloVoz() {
        boolean sim = voz.ligada();
        ligarVoz.setText(sim ? "Desligar o “ok assistente”" : "Ligar o “ok assistente”");
        campo.setHint(sim ? "Diga: ok assistente" : "Ex.: abre apple e natura");
        mic.setImageTintList(ColorStateList.valueOf(getColor(sim ? R.color.ouvindo : R.color.texto)));
        mic.setContentDescription(sim ? "Falar o pedido. Assistente ligado; segure para desligar" : "Falar o pedido. Segure para ligar o assistente");
    }

    private void espere() { if (falado) voz.dizer("Espere eu terminar."); Toast.makeText(this, "Espere eu terminar o que estou fazendo.", Toast.LENGTH_SHORT).show(); }

    private void executar(String texto) {
        if (ocupado) { espere(); return; }
        esconderAviso();
        String chamado = Assistente.depoisDoNome(texto);
        if (chamado != null && !chamado.isEmpty()) { campo.setText(chamado); executar(chamado); return; }
        if (semNome != null) {
            Pasta p = semNome;
            semNome = null;
            if (Assistente.ehParar(texto)) { campo.setText(""); avisar("Certo, não criei nada."); return; }
            if (Pasta.ler(texto) == null && Pasta.arrumar(texto) != null) { criarPasta(new Pasta(Pasta.arrumar(texto), p.dentro)); return; }
        }
        Pasta pasta = Pasta.ler(texto);
        if (pasta != null) { criarPasta(pasta); return; }
        if (Comando.limpar(texto).matches("(configura|configurar|liga|ligar|conecta|conectar)( o| a)?( pasta no| pastas do)?( google)? drive")) { campo.setText(""); ligarDrive(); return; }
        if (Assistente.ehDesligar(texto) || Assistente.ehLigar(texto)) {
            campo.setText("");
            if (Assistente.ehLigar(texto) != voz.ligada()) trocarAssistente();
            else avisar(voz.ligada() ? "O assistente já está ligado." : "O assistente já está desligado.");
            return;
        }
        String resposta = Assistente.responder(texto, java.util.Calendar.getInstance());
        if (resposta != null) { campo.setText(""); avisar(resposta); return; }
        Lugar lugar = Lugar.ler(texto);
        if (lugar != null) { if (falado) voz.dizer(Assistente.anunciar(lugar)); irAoLugar(lugar); return; }
        List<Comando> lista = Comando.ler(texto);
        if (falado) voz.dizer(Assistente.anunciar(lista));
        if (lista.isEmpty()) { avisar("Não entendi. Comece com abre, entra, pesquisa, toca, rola, print ou fecha."); return; }
        rodar(new ArrayDeque<>(lista), texto, new ArrayList<>());
    }

    // ---------- pastas no Drive ----------

    private void criarPasta(Pasta p) {
        campo.setText("");
        if (!ponte.ligada()) {
            if (falado) voz.dizer("Antes, preciso que você ligue o Drive. O passo a passo está na tela.");
            ligarDrive();
            return;
        }
        if (p.nome == null) {
            semNome = p;
            if (falado && voz.ligada()) voz.atender();
            avisar("Qual o nome da pasta?");
            return;
        }
        ocupado = true;
        avisar("Criando a pasta " + p.nome + "…");
        ponte.criar(p, (erro, nome, link, existia) -> {
            ocupado = false;
            if (erro != null) { avisar(erro); return; }
            String t = existia ? "Já existe uma pasta " + nome + " no Drive. Não criei outra." : "Pasta " + nome + " criada no Drive" + (p.dentro == null ? "." : ", dentro de " + p.dentro + ".");
            if (link == null) avisar(t);
            else avisar(t, "Abrir", () -> { esconderAviso(); abrirNoDrive(link); });
        });
    }
    private void abrirNoDrive(String link) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
        try { startActivity(new Intent(i).setPackage("com.google.android.apps.docs")); }
        catch (ActivityNotFoundException e) {
            try { startActivity(i); } catch (ActivityNotFoundException e2) { avisar("Não achei o app do Google Drive."); }
        }
    }

    /** O passo a passo para a pessoa ligar o Drive dela, uma vez só. */
    private void ligarDrive() {
        if (passos != null && passos.isShowing()) return;
        LinearLayout c = coluna();
        c.setPadding(dp(20), dp(8), dp(20), dp(12));
        c.addView(passo("1. Copie o código"));
        Button copiar = botao("Copiar o código", true, () -> { });
        copiar.setOnClickListener(v -> {
            try (java.io.InputStream s = getResources().openRawResource(R.raw.ponte)) {
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                for (int n; (n = s.read(buf)) > 0; ) b.write(buf, 0, n);
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Ponte do Recorte", b.toString("UTF-8") + "\n"));
                copiar.setText("Copiado");
            } catch (java.io.IOException e) { copiar.setText("Não consegui copiar"); }
        });
        c.addView(copiar, new LinearLayout.LayoutParams(-1, dp(52)));
        c.addView(passo("2. No site do Google, toque no começo da primeira linha, antes de “function”, segure e escolha Colar. Depois toque no disquete para salvar."));
        c.addView(botao("Abrir o site do Google", true, () -> {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://script.google.com/home/projects/create"));
            try { startActivity(new Intent(i).setPackage(Comando.CHROME)); } catch (ActivityNotFoundException e) { startActivity(i); }
        }), new LinearLayout.LayoutParams(-1, dp(52)));
        c.addView(passo("3. Toque em Implantar, Nova implantação. Na engrenagem, escolha App da Web.\n\nExecutar como: Eu\nQuem pode acessar: Qualquer pessoa\n\nToque em Implantar e autorize com a sua conta."));
        c.addView(passo("4. Copie o link que termina em /exec e cole aqui:"));
        EditText link = new EditText(this);
        link.setHint("https://script.google.com/…/exec");
        link.setTextSize(15);
        link.setTextColor(getColor(R.color.texto));
        link.setHintTextColor(getColor(R.color.apoio));
        link.setSingleLine(true);
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        c.addView(link, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView situacao = texto("", 15, R.color.ouvindo);
        situacao.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        c.addView(situacao);
        Button ligar = botao("Ligar o Drive", true, () -> { });
        ligar.setOnClickListener(v -> {
            String l = Pasta.link(link.getText().toString());
            if (l == null) { situacao.setText("Esse não é o link certo. Ele começa com https://script.google.com e termina em /exec."); return; }
            ligar.setEnabled(false);
            situacao.setText("Testando…");
            ponte.ligar(l, erro -> {
                ligar.setEnabled(true);
                if (erro != null) { situacao.setText(erro); return; }
                if (passos != null) passos.dismiss();
                avisar("Drive ligado. Agora é só pedir: cria uma pasta clientes no drive.");
            });
        });
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, dp(52));
        ll.topMargin = dp(8);
        c.addView(ligar, ll);
        ScrollView r = new ScrollView(this);
        r.addView(c);
        passos = new AlertDialog.Builder(this).setTitle("Ligar o seu Drive").setView(r).setNegativeButton("Fechar", null).setCancelable(false).show();
    }
    private TextView passo(String t) {
        TextView v = texto(t, 16, R.color.texto);
        v.setPadding(0, dp(18), 0, dp(8));
        return v;
    }

    /** Abre outro app na busca, na rota ou no perfil pedido. Se ele não aceitar o link, abre na tela inicial dele. */
    private void irAoLugar(Lugar l) {
        Intent inicio = getPackageManager().getLaunchIntentForPackage(l.app.pacote);
        if (inicio == null && l.app == Lugar.App.TIKTOK) {
            List<ResolveInfo> todos = instalados();
            for (int i : Comando.acharApp("tiktok", nomes(todos))) inicio = getPackageManager().getLaunchIntentForPackage(todos.get(i).activityInfo.packageName);
        }
        if (inicio == null) { avisar("O " + l.app.nome + " não está instalado neste celular."); return; }
        campo.setText("");
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(l.link())).setPackage(inicio.getPackage() != null ? inicio.getPackage() : inicio.getComponent().getPackageName())); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, "O " + l.app.nome + " não deixou ir direto. Procure por: " + l.alvo, Toast.LENGTH_LONG).show();
            startActivity(inicio);
        }
    }

    /** Um passo de cada vez, porque o print espera a página carregar. No erro, o texto fica no campo. */
    private void rodar(Deque<Comando> fila, String texto, List<Intent> fora) {
        while (!fila.isEmpty()) {
            Comando c = fila.poll();
            if (c.noChrome || ehOutroApp(c)) {
                String erro = outroApp(c, fora);
                if (erro != null) { soltarMaos(); avisar(erro); return; }
                continue;
            }
            if (c.tipo.compareTo(Comando.Tipo.ENTRAR) >= 0) {
                aVista(c, texto, () -> rodar(fila, texto, fora));
                return;
            }
            soltarMaos();
            String erro = c.tipo == Comando.Tipo.PESQUISAR ? pesquisar(c.alvo)
                    : c.tipo == Comando.Tipo.ABRIR ? abrir(c.alvo)
                    : c.tipo == Comando.Tipo.FECHAR ? fechar(c.alvo)
                    : c.tipo == Comando.Tipo.PRINT && c.alvo == null ? (abas.atual == null ? "Abra um site antes de tirar print." : null)
                    : mostrar(c.alvo);
            if (erro != null) { avisar(erro); return; }
            if (c.tipo == Comando.Tipo.PRINT) {
                print(c.modo, () -> rodar(fila, texto, fora));
                return;
            }
        }
        if (falado && maos != null) voz.dizer("Pronto.");
        soltarMaos();
        if (campo.getText().toString().trim().equals(texto.trim())) campo.setText("");
        for (Intent i : fora) startActivity(i); // por último, porque sai do Recorte
    }

    /** Site conhecido ou endereço abre no Recorte; os outros nomes são procurados entre os apps do celular. */
    private boolean ehOutroApp(Comando c) {
        if (c.tipo != Comando.Tipo.ABRIR && c.tipo != Comando.Tipo.ENTRAR || c.alvo == null || c.alvo.equals(Comando.TODOS)) return false;
        if (c.app || Comando.pacote(c.alvo) != null) return true;
        return Comando.endereco(c.alvo) == null && abas.achar(c.alvo).isEmpty() && !Comando.acharApp(c.alvo, nomes(instalados())).isEmpty();
    }

    private List<ResolveInfo> instalados() {
        List<ResolveInfo> l = new ArrayList<>(getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        l.removeIf(r -> r.activityInfo.packageName.equals(getPackageName()));
        return l;
    }
    private List<String> nomes(List<ResolveInfo> l) {
        List<String> n = new ArrayList<>();
        for (ResolveInfo r : l) n.add(r.loadLabel(getPackageManager()).toString());
        return n;
    }

    /** Prepara a abertura de outro app. Devolve o erro, se houver. */
    private String outroApp(Comando c, List<Intent> fora) {
        if (c.noChrome) {
            if (getPackageManager().getLaunchIntentForPackage(Comando.CHROME) == null) return "O Chrome não está instalado ou está desativado.";
            String url = c.tipo == Comando.Tipo.PESQUISAR ? Comando.pesquisa(c.alvo) : Comando.endereco(c.alvo);
            if (url == null && c.alvo == null) return "Qual site eu abro no Chrome?";
            if (url == null) url = Comando.pesquisa(c.alvo); // não sabe o endereço: mostra as opções para a pessoa escolher
            fora.add(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(Comando.CHROME).putExtra("create_new_tab", true));
            return null;
        }
        String pacote = Comando.pacote(c.alvo);
        if (pacote == null) {
            List<ResolveInfo> todos = instalados();
            List<String> nomes = nomes(todos);
            List<Integer> achados = Comando.acharApp(c.alvo, nomes);
            if (achados.size() > 1) {
                Set<String> quais = new LinkedHashSet<>();
                for (int i : achados) quais.add(nomes.get(i));
                if (quais.size() > 1) return "Achei mais de um app: " + String.join(", ", quais) + ". Digite o nome completo.";
            }
            if (!achados.isEmpty()) pacote = todos.get(achados.get(0)).activityInfo.packageName;
        }
        Intent i = pacote == null ? null : getPackageManager().getLaunchIntentForPackage(pacote);
        if (i == null) return "Não achei o app " + c.alvo + " neste celular. Veja se ele está instalado.";
        fora.add(i);
        return null;
    }

    private static String semEndereco(String alvo) {
        return "Não sei o endereço de “" + alvo + "”. Digite completo, como loja.com.br, ou peça: pesquisa " + alvo;
    }

    /** Reaproveita a aba da pesquisa anterior, para não gastar as 3. */
    private String pesquisar(String assunto) {
        if (assunto == null) return "O que eu pesquiso?";
        String url = Comando.pesquisa(assunto);
        for (Abas.Aba a : abas.lista) if (Comando.ehPesquisa(a.url)) {
            abas.atual = a;
            a.url = url;
            WebView w = paginas.get(a);
            if (w != null) { estados.put(w, Estado.CARREGANDO); w.loadUrl(url); }
            desenhar();
            return null;
        }
        if (abas.cheia()) return "Já tem 3 sites abertos. Feche um antes de pesquisar.";
        abas.abrir(new Abas.Aba(url));
        desenhar();
        return null;
    }

    // ---------- mexer no site à vista ----------

    private void aVista(Comando c, String texto, Runnable depois) {
        if (c.tipo != Comando.Tipo.ENTRAR && (abas.atual == null || paginas.get(abas.atual) == null)) { soltarMaos(); avisar("Abra um site antes."); return; }
        if (c.alvo == null && (c.tipo == Comando.Tipo.ENTRAR || c.tipo == Comando.Tipo.PROCURAR || c.tipo == Comando.Tipo.TOCAR)) {
            soltarMaos();
            avisar(c.tipo == Comando.Tipo.ENTRAR ? "Em qual site eu entro?" : c.tipo == Comando.Tipo.TOCAR ? "Em qual botão ou link eu toco?" : "O que eu procuro?");
            return;
        }
        String url = c.tipo == Comando.Tipo.ENTRAR ? Comando.endereco(c.alvo) : null;
        if (c.tipo == Comando.Tipo.ENTRAR && url == null) { soltarMaos(); avisar(semEndereco(c.alvo)); return; }
        pegarMaos(texto);
        switch (c.tipo) {
            case ENTRAR:
                maos.entrar(campo, enviar, url.replaceFirst("^https://", ""), () -> {
                    String erro = abrir(c.alvo);
                    trava.bringToFront();
                    if (erro != null) falhouAVista(erro, null, null);
                    return erro == null;
                }, depois);
                break;
            case PROCURAR:
                String noGoogle = c.alvo + " site:" + abas.atual.dominio();
                maos.procurar(c.alvo, () -> executar("pesquisa " + noGoogle), () -> maos.rolar(null, depois));
                break;
            case TOCAR: maos.tocarEm(c.alvo, depois); break;
            case ROLAR: maos.rolar(c.alvo, depois); break;
            default: maos.voltar(depois);
        }
    }

    private void pegarMaos(String texto) {
        if (maos != null) return;
        ocupado = true;
        pedido = texto;
        campo.clearFocus();
        trava = new View(this); // segura os toques da pessoa enquanto o dedo trabalha
        trava.setClickable(true);
        palco.addView(trava, new FrameLayout.LayoutParams(-1, -1));
        maos = new Maos(this, dedo, h, () -> aberto && abas.atual != null ? paginas.get(abas.atual) : null,
                w -> estados.get(w) == Estado.CARREGANDO && w.getProgress() < 85, new Maos.Ouvinte() {
            @Override public void passo(String t) { avisar(t, "Parar", TelaPrincipal.this::pararMaos); }
            @Override public void falhou(String m, String acao, Runnable fazer) { falhouAVista(m, acao, fazer); }
        });
    }

    /** Terminou: some o dedo e a pessoa volta a mexer. */
    private void soltarMaos() {
        if (maos == null) return;
        maos.parar();
        maos = null;
        palco.removeView(trava);
        trava = null;
        ocupado = false;
        esconderAviso();
        campo.setText("");
    }
    private void pararMaos() {
        if (maos == null) return;
        soltarMaos();
        avisar("Parei.");
        h.postDelayed(someSozinho, 2500);
    }
    /** No erro, o pedido volta para o campo, para corrigir. */
    private void falhouAVista(String motivo, String acao, Runnable fazer) {
        String t = pedido;
        soltarMaos();
        campo.setText(t);
        campo.setSelection(campo.length());
        if (acao == null) avisar(motivo); else avisar(motivo, acao, () -> { campo.setText(""); fazer.run(); });
    }

    // ---------- print ----------

    private void print(Comando.Modo modo, Runnable depois) {
        ocupado = true;
        // Sem dizer o quê, vai direto para a imagem, que é o mais usado. A página inteira fica a um toque.
        boolean imagem = modo == Comando.Modo.IMAGEM || modo == Comando.Modo.ESCOLHER;
        esperarPagina(imagem ? Comando.Modo.IMAGEM : modo, abas.atual, SystemClock.elapsedRealtime() + (imagem ? 6000 : 15000), depois);
    }

    private void esperarPagina(Comando.Modo modo, Abas.Aba a, long limite, Runnable depois) {
        WebView w = paginas.get(a);
        Estado e = estados.get(w);
        if (w == null || a != abas.atual) { semPrint("Não tirei o print, porque o site saiu da tela."); return; }
        if (e == Estado.FALHOU) { ocupado = false; return; } // o aviso de "Tentar de novo" já está na tela
        // Para escolher uma imagem, não precisa esperar o site terminar de carregar tudo.
        boolean serve = e == Estado.PRONTA || modo == Comando.Modo.IMAGEM && w.getProgress() >= 70;
        if (!serve && SystemClock.elapsedRealtime() < limite) {
            h.postDelayed(() -> esperarPagina(modo, a, limite, depois), 300);
            return;
        }
        if (modo == Comando.Modo.IMAGEM) { escolherImagem(a, w, depois); return; }
        // Dá tempo de o teclado descer e das animações de entrada terminarem.
        h.postDelayed(() -> {
            if (!naTela(a, w)) semPrint("Não tirei o print, porque o site saiu da tela.");
            else if (modo == Comando.Modo.PAGINA) paginaInteira(a, w, depois);
            else copiarESalvar(w, new Rect(0, 0, w.getWidth(), w.getHeight()), a.dominio(), "tela", "Print de " + a.dominio() + " salvo", depois);
        }, modo == Comando.Modo.PAGINA ? 600 : 1500);
    }

    private boolean naTela(Abas.Aba a, WebView w) { return aberto && a == abas.atual && paginas.get(a) == w && w.getWidth() > 0; }

    private void copiarESalvar(WebView w, Rect area, String dominio, String tipo, String aviso, Runnable depois) {
        Fotos.copiar(getWindow(), w, area, h, b -> {
            if (b == null) { semPrint("O print não saiu. Tente de novo."); return; }
            Fotos.salvar(this, b, Fotos.nome(dominio, tipo), false, h, u -> {
                if (u == null) semPrint("Não consegui salvar o print. Veja se o celular tem espaço livre.");
                else salvo(aviso, u, depois);
            });
        });
    }

    private void salvo(String texto, Uri u, Runnable depois) {
        ocupado = false;
        esconderAviso();
        depois.run();
        if (aviso.getVisibility() == View.VISIBLE || ocupado) return; // o que veio depois do print importa mais
        avisar(texto + " na galeria, em Referencias.", "Ver", () -> ver(u));
        h.postDelayed(someSozinho, 6000);
    }
    private final Runnable someSozinho = this::esconderAviso;
    private void semPrint(String motivo) { ocupado = false; avisar(motivo); }

    private void paginaInteira(Abas.Aba a, WebView w, Runnable depois) {
        View trava = new View(this); // segura os toques, para o site não sair do lugar
        trava.setClickable(true);
        palco.addView(trava, new FrameLayout.LayoutParams(-1, -1));
        PaginaInteira[] p = new PaginaInteira[1];
        String d = a.dominio();
        avisar("Fotografando a página, sem tocar nela…", "Parar", () -> { p[0].parar(); avisoTexto.setText("Parando e salvando…"); });
        h.postDelayed(() -> { // o aviso muda a altura do site; espera assentar
            p[0] = new PaginaInteira(this, w, d, h, () -> naTela(a, w), new PaginaInteira.Ouvinte() {
                @Override public void andou(int n, int total) { avisoTexto.setText("Fotografando a página: " + n + " de " + total + " telas"); }
                @Override public void falhou(String motivo) { palco.removeView(trava); semPrint(motivo); }
                @Override public void terminou(List<Uri> partes, boolean cortada) {
                    palco.removeView(trava);
                    if (partes.isEmpty()) { semPrint("O print não saiu. Tente de novo."); return; }
                    salvo((cortada ? "Salvei só o começo de " + d : "Página inteira de " + d + " salva")
                            + (partes.size() > 1 ? ", em " + partes.size() + " partes," : ""), partes.get(0), depois);
                }
            });
            p[0].comecar();
        }, 500);
    }

    // ---------- escolher uma imagem ----------

    private void escolherImagem(Abas.Aba a, WebView w, Runnable depois) {
        esconderAviso();
        selecaoAba = a;
        aoConcluir = depois;
        imagensSalvas = 0;
        baixo.setVisibility(View.GONE);
        escolha.setVisibility(View.VISIBLE);
        sairEscolha.setText("Cancelar");
        selecao = new Selecao(this, w, achou -> {
            if (achou == null) semMarca(a, w, "Toque na imagem que você quer. Para achar outra, role a página.");
            else {
                escolhaTexto.setText(achou ? "Se precisar, puxe os cantos para ajustar." : "Não achei o contorno sozinho. Puxe os cantos até a imagem.");
                salvarImagem.setText("Salvar imagem");
                salvarImagem.setEnabled(true);
                salvarImagem.setOnClickListener(v -> salvarSelecao(a, w));
            }
        });
        semMarca(a, w, "Toque na imagem que você quer. Para achar outra, role a página.");
        palco.addView(selecao, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Enquanto nada está marcado, o botão principal oferece a página inteira. */
    private void semMarca(Abas.Aba a, WebView w, String texto) {
        escolhaTexto.setText(texto);
        salvarImagem.setText("Página inteira");
        salvarImagem.setEnabled(true);
        salvarImagem.setOnClickListener(v -> {
            Runnable depois = aoConcluir;
            fecharSelecao();
            h.postDelayed(() -> { if (naTela(a, w)) paginaInteira(a, w, depois); else semPrint("Não tirei o print, porque o site saiu da tela."); }, 300);
        });
    }

    /** Salva e continua na escolha, para pegar várias imagens seguidas. */
    private void salvarSelecao(Abas.Aba a, WebView w) {
        Rect r = selecao.area();
        if (r == null || r.width() < 8 || r.height() < 8) return;
        Selecao s = selecao;
        salvarImagem.setEnabled(false);
        s.setVisibility(View.INVISIBLE); // a marca não pode sair na foto
        h.postDelayed(() -> {
            if (selecao != s) return;
            if (!naTela(a, w)) { fecharSelecao(); semPrint("Não tirei o print, porque o site saiu da tela."); return; }
            Fotos.copiar(getWindow(), w, r, h, b -> {
                if (selecao != s) return;
                s.limpar();
                s.setVisibility(View.VISIBLE);
                if (b == null) { escolhaTexto.setText("O print não saiu. Toque na imagem de novo."); return; }
                Fotos.salvar(this, b, Fotos.nome(a.dominio(), "imagem"), false, h, u -> {
                    if (selecao != s) return;
                    if (u == null) { escolhaTexto.setText("Não consegui salvar. Veja se o celular tem espaço livre."); return; }
                    ultimaImagem = u;
                    imagensSalvas++;
                    sairEscolha.setText("Concluir");
                    if (s.vazia()) escolhaTexto.setText((imagensSalvas == 1 ? "Imagem salva" : imagensSalvas + " imagens salvas") + " em Referencias. Toque em outra ou conclua.");
                });
            });
        }, 120);
    }

    private void fecharSelecao() {
        if (selecao == null) return;
        palco.removeView(selecao);
        selecao = null;
        selecaoAba = null;
        aoConcluir = null;
        escolha.setVisibility(View.GONE);
        baixo.setVisibility(View.VISIBLE);
    }

    /** Cancelar, Concluir ou a tecla voltar. */
    private void sairDaSelecao() {
        if (selecao == null) return;
        String dominio = selecaoAba.dominio();
        Runnable depois = aoConcluir;
        fecharSelecao();
        if (imagensSalvas == 0) { ocupado = false; campo.setText(""); return; }
        salvo(imagensSalvas == 1 ? "Imagem de " + dominio + " salva" : imagensSalvas + " imagens de " + dominio + " salvas", ultimaImagem, depois);
    }

    private LinearLayout barraEscolha() {
        LinearLayout c = coluna();
        c.setPadding(dp(12), dp(8), dp(12), dp(8));
        escolhaTexto = texto("", 15, R.color.texto);
        escolhaTexto.setLines(2);
        escolhaTexto.setGravity(Gravity.CENTER_VERTICAL);
        escolhaTexto.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        c.addView(escolhaTexto);
        LinearLayout l = new LinearLayout(this);
        l.addView(sairEscolha = botao("Cancelar", false, this::sairDaSelecao), new LinearLayout.LayoutParams(0, dp(52), 1));
        salvarImagem = botao("Salvar imagem", true, () -> { });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1.4f);
        p.setMarginStart(dp(8));
        l.addView(salvarImagem, p);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = dp(8);
        c.addView(l, pl);
        c.setVisibility(View.GONE);
        return c;
    }

    private void ver(Uri u) {
        esconderAviso();
        try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, getContentResolver().getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
        catch (ActivityNotFoundException e) { avisar("Não achei um app de galeria para abrir o print."); }
    }

    // ---------- sites ----------

    private String abrir(String alvo) {
        String url = Comando.endereco(alvo);
        if (url == null) return alvo == null ? "Qual site eu abro?"
                : semEndereco(alvo);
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
        if (alvo == null || alvo.equals(Comando.TODOS)) return "Faço um site por vez. Qual deles?";
        if (Comando.pacote(alvo) != null && abas.achar(alvo).isEmpty()) return "Para isso, digite: abre o " + alvo;
        List<Abas.Aba> l = abas.achar(alvo);
        if (l.size() != 1) return naoSei(alvo, l);
        abas.atual = l.get(0);
        desenhar();
        return null;
    }

    private String fechar(String alvo) {
        if (abas.lista.isEmpty()) return "Não tem nenhum site aberto.";
        if (Comando.pacote(alvo) != null && abas.achar(alvo).isEmpty()) return "Esse é outro app. Feche por ele.";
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
        if (w != null) { estados.remove(w); palco.removeView(w); w.destroy(); }
        desenhar();
    }

    // ---------- desenho ----------

    private void desenhar() {
        if (selecao != null && selecaoAba != abas.atual) { fecharSelecao(); ocupado = false; }
        faixa.removeAllViews();
        for (Abas.Aba a : abas.lista) {
            boolean sim = a == abas.atual;
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), caixa(sim ? R.color.botao : R.color.campo), null));
            c.setContentDescription("Site " + a.dominio() + (sim ? ", na tela" : ""));
            c.setOnClickListener(v -> { pararMaos(); abas.atual = a; desenhar(); });
            TextView n = texto(a.nome(), 15, sim ? R.color.botao_texto : R.color.texto);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            n.setPadding(dp(12), 0, sim ? 0 : dp(12), 0);
            c.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            if (sim) {
                TextView x = texto("×", 22, R.color.botao_texto);
                x.setGravity(Gravity.CENTER);
                x.setContentDescription("Fechar " + a.dominio());
                x.setOnClickListener(v -> { pararMaos(); fecharAba(a); });
                c.addView(x, new LinearLayout.LayoutParams(dp(44), -1));
            }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(48), sim ? 1.3f : 1);
            l.setMarginEnd(dp(8));
            faixa.addView(c, l);
        }
        if (!abas.cheia() && !abas.lista.isEmpty()) {
            Button mais = botao("+", false, () -> {
                pararMaos();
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
        rotuloEnviar();
        guardar();
    }

    private void progresso(int p) {
        carregando.setProgress(p);
        carregando.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
    }

    private void avisar(String t) { avisar(t, "Ok", this::esconderAviso); }
    private void avisar(String t, String acao, Runnable r) {
        avisoTexto.setText(t);
        avisoAcao.setText(acao);
        avisoAcao.setOnClickListener(v -> r.run());
        h.removeCallbacks(someSozinho);
        aviso.setVisibility(View.VISIBLE);
        if (falado && voz != null && !acao.equals("Parar")) voz.dizer(t);
    }
    private void esconderAviso() { h.removeCallbacks(someSozinho); aviso.setVisibility(View.GONE); }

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
            @Override public void onPageStarted(WebView v, String url, Bitmap icone) {
                if (!"about:blank".equals(url)) estados.put(v, Estado.CARREGANDO);
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (estados.get(v) == Estado.CARREGANDO) estados.put(v, Estado.PRONTA);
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
                soltarMaos();
                fecharAba(a);
                avisar(a.dominio() + " ficou pesado demais e fechou.", "Abrir de novo", () -> executar("abre " + a.dominio()));
                return true;
            }
        });
        paginas.put(a, w);
        estados.put(w, Estado.CARREGANDO);
        palco.addView(w, new FrameLayout.LayoutParams(-1, -1));
        return w;
    }

    private void naoAbriu(WebView v, Abas.Aba a) {
        estados.put(v, Estado.FALHOU);
        if (maos != null) soltarMaos();
        v.loadUrl("about:blank");
        if (!abas.lista.contains(a)) return;
        avisar("Não consegui abrir " + a.dominio() + ". Confira o endereço e a internet.", "Tentar de novo", () -> {
            esconderAviso();
            WebView w = paginas.get(a);
            if (w != null) { estados.put(w, Estado.CARREGANDO); w.loadUrl(a.url); }
        });
    }

    // ---------- ciclo de vida ----------

    @Override public void onBackPressed() {
        if (maos != null) { pararMaos(); return; }
        if (selecao != null) { sairDaSelecao(); return; }
        WebView w = abas.atual == null ? null : paginas.get(abas.atual);
        if (w != null && w.canGoBack()) w.goBack(); else moveTaskToBack(true);
    }
    @Override protected void onPause() { super.onPause(); aberto = false; voz.sumiu(); pararMaos(); for (WebView w : paginas.values()) w.onPause(); }
    @Override protected void onResume() {
        super.onResume();
        aberto = true;
        voz.apareceu();
        WebView w = abas.atual == null ? null : paginas.get(abas.atual);
        if (w != null) w.onResume();
    }
    @Override protected void onDestroy() {
        voz.acabar();
        if (passos != null) passos.dismiss();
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
