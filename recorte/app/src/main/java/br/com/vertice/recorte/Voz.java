package br.com.vertice.recorte;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import java.util.*;

/** Fala e escuta. Só escuta com o Recorte na tela e o "ok assistente" ligado. */
final class Voz {
    interface Ouvinte {
        /** Alguém chamou pelo nome. pedido vazio = só chamou. */
        void chamou(String pedido);
        /** Falou depois do "Pode falar". */
        void pediu(String pedido);
        void ouvindo(boolean atendendo, String parcial);
        void naoOuviu();
        void desligou(String motivo);
    }

    private final Activity tela;
    private final Handler h;
    private final Ouvinte ouvinte;
    private TextToSpeech fala;
    private boolean falaPronta;
    private String naFila;
    private SpeechRecognizer ouvido;
    private boolean ligada, visivel, falando, atendendo, escutando, mudo;
    private int falhas, vez;
    /** Jeitos de entender a voz, do preferido ao último: no próprio celular, pela internet e pelo app Google. */
    private final List<ComponentName> servicos = new ArrayList<>();
    private int jeito;

    Voz(Activity tela, Handler h, Ouvinte ouvinte) { this.tela = tela; this.h = h; this.ouvinte = ouvinte; }

    // ---------- falar ----------

    void dizer(String t) {
        if (t == null || t.isEmpty()) return;
        if (fala == null) {
            naFila = t;
            fala = new TextToSpeech(tela.getApplicationContext(), s -> h.post(() -> {
                if (fala == null || s != TextToSpeech.SUCCESS) { naFila = null; return; }
                int l = fala.setLanguage(new Locale("pt", "BR"));
                falaPronta = l != TextToSpeech.LANG_MISSING_DATA && l != TextToSpeech.LANG_NOT_SUPPORTED;
                fala.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { h.post(() -> calou(id)); }
                    @Override public void onError(String id) { h.post(() -> calou(id)); }
                });
                String p = naFila;
                naFila = null;
                if (p != null) dizer(p);
            }));
            return;
        }
        if (!falaPronta) { if (naFila != null) naFila = t; return; }
        pararDeEscutar(); // para não ouvir a própria voz
        falando = true;
        String id = "f" + (++vez);
        if (fala.speak(t, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) { calou(id); return; }
        h.postDelayed(() -> calou(id), 3000 + t.length() * 120L); // se o celular não avisar que terminou
    }
    private void calou(String id) {
        if (!falando || !id.equals("f" + vez)) return;
        falando = false;
        escutar(250);
    }

    // ---------- escutar ----------

    boolean ligada() { return ligada; }

    void ligar() {
        if (!SpeechRecognizer.isRecognitionAvailable(tela)) { ouvinte.desligou("Este celular não tem reconhecimento de voz ligado. Instale ou ative o app Google."); return; }
        servicos.clear();
        servicos.add(null); // o padrão do celular, sem internet
        servicos.add(null); // o padrão do celular, do jeito que ele quiser
        for (ResolveInfo r : tela.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0))
            if (r.serviceInfo.packageName.equals("com.google.android.googlequicksearchbox")) servicos.add(new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name));
        jeito = 0;
        ligada = true;
        falhas = 0;
        escutar(100);
    }
    void desligar() { ligada = false; atendendo = false; pararDeEscutar(); }

    /** O próximo que a pessoa falar já é o pedido. */
    void atender() { atendendo = true; if (!falando) { pararDeEscutar(); escutar(150); } }

    void apareceu() { visivel = true; escutar(400); }
    void sumiu() { visivel = false; atendendo = false; pararDeEscutar(); }
    void acabar() {
        ligada = false;
        pararDeEscutar();
        if (fala != null) { fala.shutdown(); fala = null; }
    }

    private final Runnable comecar = this::comecarAgora;
    private void escutar(long daquiA) {
        h.removeCallbacks(comecar);
        if (ligada && visivel && !falando) h.postDelayed(comecar, daquiA);
    }

    private void pararDeEscutar() {
        h.removeCallbacks(comecar);
        h.removeCallbacks(travou);
        silenciar(false);
        escutando = false;
        if (ouvido != null) { ouvido.destroy(); ouvido = null; }
    }

    private void comecarAgora() {
        if (!ligada || !visivel || falando || escutando) return;
        if (ouvido == null) {
            ComponentName s = servicos.get(jeito);
            ouvido = s == null ? SpeechRecognizer.createSpeechRecognizer(tela) : SpeechRecognizer.createSpeechRecognizer(tela, s);
            ouvido.setRecognitionListener(new Escuta());
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, tela.getPackageName());
        // Esperando o chamado, prefere entender no próprio celular; no pedido, usa o melhor que houver.
        if (!atendendo && jeito == 0) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        escutando = true;
        if (!atendendo) silenciar(true); // tira o bipe que o Android toca a cada volta
        ouvinte.ouvindo(atendendo, null);
        ouvido.startListening(i);
        h.removeCallbacks(travou);
        h.postDelayed(travou, 25000);
    }
    /** Alguns celulares param de responder: recomeça. */
    private final Runnable travou = () -> { pararDeEscutar(); escutar(500); };

    private void silenciar(boolean sim) {
        if (sim == mudo) return;
        AudioManager a = tela.getSystemService(AudioManager.class);
        if (sim && (a.isMusicActive() || a.isStreamMute(AudioManager.STREAM_MUSIC))) return; // não mexe na música da pessoa
        try { a.adjustStreamVolume(AudioManager.STREAM_MUSIC, sim ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); mudo = sim; }
        catch (SecurityException e) { mudo = false; }
    }

    private final class Escuta implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle b) { h.postDelayed(() -> silenciar(false), 500); }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int t, Bundle b) { }
        @Override public void onPartialResults(Bundle b) {
            List<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (atendendo && l != null && !l.isEmpty() && !l.get(0).isEmpty()) ouvinte.ouvindo(true, l.get(0));
        }
        @Override public void onResults(Bundle b) {
            if (!escutando) return;
            terminou();
            falhas = 0;
            List<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l == null || l.isEmpty()) { vazio(); return; }
            if (atendendo) {
                String nome = Assistente.depoisDoNome(l.get(0)), p = nome == null || nome.isEmpty() ? l.get(0) : nome;
                atendendo = false;
                ouvinte.pediu(p);
            } else {
                String achou = null;
                for (String s : l) { achou = Assistente.depoisDoNome(s); if (achou != null) break; }
                if (achou != null) ouvinte.chamou(achou);
            }
            escutar(300);
        }
        @Override public void onError(int e) {
            if (!escutando) return;
            terminou();
            if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { falhas = 0; vazio(); return; }
            if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { desligar(); ouvinte.desligou("Sem a permissão do microfone eu não consigo escutar."); return; }
            if (e == 12 || e == 13) { // este jeito não tem o português
                if (outroJeito()) return;
                desligar();
                ouvinte.desligou("O reconhecimento de voz deste celular está sem o português. Baixe em Ajustes, na parte de idiomas e voz, e ligue de novo.");
                return;
            }
            if (++falhas > 6) {
                falhas = 0;
                if (outroJeito()) return;
                desligar(); ouvinte.desligou("O reconhecimento de voz parou. Confira a internet e ligue de novo."); return; }
            if (ouvido != null) { ouvido.destroy(); ouvido = null; }
            escutar(700L * falhas);
        }
        private boolean outroJeito() {
            if (jeito + 1 >= servicos.size()) return false;
            jeito++;
            if (ouvido != null) { ouvido.destroy(); ouvido = null; }
            escutar(300);
            return true;
        }
        private void terminou() { escutando = false; h.removeCallbacks(travou); silenciar(false); }
        private void vazio() {
            boolean era = atendendo;
            atendendo = false;
            if (era) ouvinte.naoOuviu();
            escutar(300);
        }
    }
}
