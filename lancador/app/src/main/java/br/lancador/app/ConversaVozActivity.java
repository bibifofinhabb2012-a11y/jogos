package br.lancador.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversa com a voz da assistente (2.2). A conversa ao vivo do Gemini é a mais rápida, mas sempre fala com uma voz
 * do Gemini. Aqui é por turnos, com a voz escolhida (a do Orfeu, uma do Android, Gemini ou ElevenLabs): o reconhecimento
 * de voz do Android ouve, a IA de texto (qualquer serviço, com reserva) responde e pode fazer as mesmas ações do
 * Falar com a assistente, e a resposta sai pela Voz. Quando ela termina de falar, volta a ouvir sozinha.
 * "Interromper" corta a fala e já ouve; duas vezes sem ouvir nada, ela espera um toque em Falar.
 */
public class ConversaVozActivity extends TelaBase {
    private static final int P_MIC = 1;
    private static final String INSTR = "Agora é uma conversa falada, por turnos. Responda curto e natural, como quem conversa (uma a três frases), "
            + "sem listas nem símbolos, porque a resposta vai ser falada. Responda SÓ com um JSON: {\"fala\":\"o que dizer\",\"acoes\":[...],\"fim\":false}.\n"
            + Acoes.LISTA
            + "Ações só quando a pessoa pedir algo para fazer; numa conversa comum, \"acoes\" fica vazio. "
            + "Se a pessoa se despedir ou pedir para encerrar, responda com uma despedida curta e \"fim\":true. Não suponha o gênero de quem fala.";

    private SpeechRecognizer ouvido;
    private final List<String[]> conversa = new ArrayList<>(); // {quem, texto}
    private boolean ouvindo = false, pensando = false, acabou = false;
    private int silencios = 0;
    private android.widget.TextView estado;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Conversa com a voz de " + Persona.nome(this));
        botaoBarra("Interromper e falar", () -> { Voz.calar(); ouvir(); });
        botaoBarra("Escrever", () -> { pararDeOuvir(); Voz.calar(); pedirTexto("O que você quer dizer?", "", this::responder); });
        botaoBarra("Encerrar", this::finish);
        estado = texto("");
        if (!IA.temTexto(this)) {
            estado.setText("Falta a chave da IA, em " + IA.CAMINHO_CHAVES + ".");
            linha("Abrir Serviços e chaves", null, () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave")), null);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            estado.setText("Este celular não tem reconhecimento de voz. Use Escrever.");
            return;
        }
        ouvido = SpeechRecognizer.createSpeechRecognizer(this);
        ouvido.setRecognitionListener(ouvinte);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, P_MIC);
        else if (b == null) comecar();
    }

    @Override
    public void onRequestPermissionsResult(int p, String[] ps, int[] r) {
        super.onRequestPermissionsResult(p, ps, r);
        if (p != P_MIC) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) comecar();
        else estado.setText("Sem o microfone, só dá para escrever.");
    }

    private void comecar() {
        String oi = "Oi" + (Persona.chamarDe(this).isEmpty() ? "" : ", " + Persona.chamarDe(this)) + "! Pode falar.";
        dizerEOuvir(oi);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx > 0) { finish(); return true; } return false; }

    @Override
    protected void onDestroy() {
        acabou = true;
        h.removeCallbacksAndMessages(null);
        Voz.calar();
        if (ouvido != null) try { ouvido.destroy(); } catch (Exception e) { /* nada */ }
        super.onDestroy();
    }

    // ---------------------------------------------------------------- Ouvir

    private void ouvir() {
        if (acabou || ouvido == null) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, P_MIC); return; }
        pararDeOuvir();
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L);
        try { ouvido.startListening(i); ouvindo = true; estado.setText("Ouvindo…"); Sons.tocar(this, "ouvir_inicio"); }
        catch (Exception e) { estado.setText("Não consegui ouvir: " + e.getMessage()); }
    }

    private void pararDeOuvir() {
        if (ouvindo && ouvido != null) try { ouvido.cancel(); } catch (Exception e) { /* nada */ }
        ouvindo = false;
    }

    private final RecognitionListener ouvinte = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle p) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { estado.setText("Entendendo…"); Sons.tocar(ConversaVozActivity.this, "ouvir_fim"); }
        @Override public void onPartialResults(Bundle p) { }
        @Override public void onEvent(int t, Bundle p) { }
        @Override public void onError(int erro) {
            ouvindo = false;
            if (acabou) return;
            if (erro == SpeechRecognizer.ERROR_NO_MATCH || erro == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                silencios++;
                if (silencios >= 2) { silencios = 0; estado.setText("Esperando. Toque em Interromper e falar quando quiser."); falar("Fico esperando. Toque em Interromper e falar."); }
                else h.postDelayed(ConversaVozActivity.this::ouvir, 300);
                return;
            }
            if (erro == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || erro == SpeechRecognizer.ERROR_CLIENT) { h.postDelayed(ConversaVozActivity.this::ouvir, 700); return; }
            estado.setText("O reconhecimento de voz falhou (" + erro + "). Toque em Interromper e falar, ou Escrever.");
        }
        @Override public void onResults(Bundle r) {
            ouvindo = false;
            ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l == null || l.isEmpty() || l.get(0).trim().isEmpty()) { onError(SpeechRecognizer.ERROR_NO_MATCH); return; }
            silencios = 0;
            responder(l.get(0).trim());
        }
    };

    // ---------------------------------------------------------------- Responder

    private void responder(String disse) {
        if (pensando || acabou) return;
        pensando = true;
        conversa.add(new String[]{"Você", disse});
        cabecalho("Você");
        texto(disse);
        estado.setText(Persona.nome(this) + " está pensando…");
        String apps = Acoes.listaDeApps(this);
        String memoria = Memoria.paraIA(this), lugares = Lugares.nomes(this);
        StringBuilder hist = new StringBuilder();
        int de = Math.max(0, conversa.size() - 13);
        for (int k = de; k < conversa.size() - 1; k++) hist.append(conversa.get(k)[0]).append(": ").append(conversa.get(k)[1]).append('\n');
        rodarFora(() -> {
            JSONObject o;
            try {
                List<Object> partes = new ArrayList<>();
                partes.add("Agora: " + android.text.format.DateFormat.format("EEEE, yyyy-MM-dd HH:mm", System.currentTimeMillis())
                        + ".\nApps instalados: " + apps
                        + (lugares.isEmpty() ? "" : "\nLugares salvos: " + lugares)
                        + (memoria.isEmpty() ? "" : "\nMemória da pessoa:\n" + memoria)
                        + (hist.length() == 0 ? "" : "\n\nA conversa até aqui:\n" + hist)
                        + "\n\nA pessoa disse agora: " + disse);
                String r = IA.perguntar(this, partes, Persona.instrucao(this) + "\n\n" + INSTR);
                try { o = ModoIA.json(r); } catch (Exception e) { o = new JSONObject().put("fala", r.trim()); }
            } catch (Exception e) {
                String m = "Não deu: " + e.getMessage();
                h.post(() -> { pensando = false; estado.setText(m); falar(m); });
                return;
            }
            JSONObject fo = o;
            h.post(() -> { pensando = false; Sons.tocar(this, "resposta"); seguir(fo); });
        });
    }

    private void seguir(JSONObject o) {
        String fala = o.optString("fala").trim();
        if (fala.isEmpty()) fala = "Certo.";
        conversa.add(new String[]{Persona.nome(this), fala});
        cabecalho(Persona.nome(this));
        texto(fala);
        JSONArray a = o.optJSONArray("acoes");
        if (a != null && a.length() > 0) {
            Voz.dizer(this, fala, true);
            Acoes.Saida s = x -> h.post(() -> { if (!acabou) { texto(x); conversa.add(new String[]{Persona.nome(this), x}); Voz.dizer(this, x); } });
            rodarFora(() -> {
                boolean saiu = false;
                StringBuilder problemas = new StringBuilder();
                for (int k = 0; k < a.length(); k++) {
                    JSONObject x = a.optJSONObject(k);
                    if (x == null) continue;
                    try { saiu |= Acoes.fazer(this, x, s); } catch (Exception e) { problemas.append(e.getMessage()).append(' '); }
                }
                boolean fs = saiu;
                h.post(() -> {
                    if (problemas.length() > 0) { texto(problemas.toString().trim()); Voz.dizer(this, problemas.toString().trim()); }
                    // abriu outro app ou janela: a conversa termina aqui (o microfone não fica ligado por trás)
                    if (fs) { acabou = true; pararDeOuvir(); estado.setText("Abri o que você pediu. A conversa terminou."); }
                    else esperarEOuvir();
                });
            });
            return;
        }
        if (o.optBoolean("fim")) { acabou = true; Voz.dizer(this, fala, true); h.postDelayed(this::finish, 2500 + fala.length() * 60L); return; }
        dizerEOuvir(fala);
    }

    private void dizerEOuvir(String t) {
        estado.setText(Persona.nome(this) + " está falando. Toque em Interromper e falar para cortar.");
        Voz.dizer(this, t, true);
        esperarEOuvir();
    }

    /** Espera a voz terminar (ela pode demorar a começar, enquanto a voz é feita) e volta a ouvir. */
    private void esperarEOuvir() {
        long ini = System.currentTimeMillis();
        Runnable[] olhar = new Runnable[1];
        olhar[0] = () -> {
            if (acabou || ouvindo || pensando) return;
            boolean cedo = System.currentTimeMillis() - ini < 900;
            if (cedo || Voz.falando()) { if (System.currentTimeMillis() - ini < 120000) h.postDelayed(olhar[0], 250); return; }
            h.postDelayed(this::ouvir, 350);
        };
        h.postDelayed(olhar[0], 250);
    }
}
