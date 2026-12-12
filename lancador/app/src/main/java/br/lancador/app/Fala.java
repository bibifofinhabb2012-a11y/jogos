package br.lancador.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Voz própria do Lançador (1.5), para falar de fora de uma janela: o ajudante (botões sem nome,
 * agente), rotinas, anúncios no fone, quem está ligando. Usa o volume do leitor de tela (acessibilidade), para não
 * ficar mais alto nem mais baixo que o TalkBack. Dentro das janelas do Lançador, o texto vai pelo próprio leitor.
 *
 * 2.16: se o motor de voz escolhido (p.ex. o Orfeu) parar de responder — o Android mata o processo do
 * mecanismo de voz para liberar memória, ou o motor fica num estado ruim depois de um tempo —, o Fala
 * percebe (o início não deu certo, ou a fala deu erro), religa o motor (reconecta a um processo recém-iniciado)
 * e, se insistir, cai na voz padrão do Android para nunca ficar calada. Volta sozinho ao motor escolhido
 * um minuto depois do último erro, quando ele já se recuperou.
 */
final class Fala {
    private Fala() {}

    private static TextToSpeech tts;
    private static boolean pronta = false;
    private static boolean reserva = false;      // caiu na voz padrão porque o motor escolhido falhou
    private static int falhas = 0;               // erros seguidos
    private static long ultimaFalha = 0;         // quando foi o último erro (para tentar o motor de novo depois)
    private static String ultimo = "";           // última fala (para repetir depois de recuperar)
    private static final List<String> fila = new ArrayList<>();

    static synchronized void falar(Context c, String t) { falar(c, t, false); }

    /** 2.26: calar a Ágata enquanto a pessoa grava uma nota de voz (padrão: sim). */
    static boolean calarAoGravar(Context c) { return Persona.prefs(c).getBoolean("calar_ao_gravar", true); }
    static void calarAoGravar(Context c, boolean v) { Persona.prefs(c).edit().putBoolean("calar_ao_gravar", v).apply(); }

    /** Algum app está gravando do microfone agora (por exemplo, uma nota de voz no WhatsApp)? */
    static boolean gravandoVoz(Context c) {
        try {
            android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return false;
            for (android.media.AudioRecordingConfiguration r : am.getActiveRecordingConfigurations()) {
                int src = r.getClientAudioSource();
                if (src == android.media.MediaRecorder.AudioSource.MIC || src == android.media.MediaRecorder.AudioSource.CAMCORDER
                        || src == android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION || src == android.media.MediaRecorder.AudioSource.DEFAULT
                        || src == android.media.MediaRecorder.AudioSource.UNPROCESSED || src == android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    return true;
            }
        } catch (Exception e) { /* nada */ }
        return false;
    }

    /** interromper: corta o que estava falando (como uma resposta nova do agente). */
    static synchronized void falar(Context c, String t, boolean interromper) {
        if (t == null || t.trim().isEmpty()) return;
        // enquanto a pessoa grava uma nota de voz, a Ágata fica quieta para não falar por cima (nem entrar na gravação)
        if (calarAoGravar(c) && gravandoVoz(c)) return;
        // depois de um tempo sem erro, tenta de novo o motor escolhido (o Orfeu já pode ter se recuperado)
        if (reserva && System.currentTimeMillis() - ultimaFalha > 60000) { reserva = false; falhas = 0; reiniciarInterno(); }
        ultimo = t;
        if (tts == null) criar(c);
        if (!pronta) { if (interromper) fila.clear(); fila.add(t); return; }
        int r;
        try { r = tts.speak(t, interromper ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "f" + System.nanoTime()); }
        catch (Exception e) { r = TextToSpeech.ERROR; }
        if (r == TextToSpeech.ERROR) aoFalhar(c.getApplicationContext());
    }

    private static void criar(Context c) {
        final Context app = c.getApplicationContext();
        String motor = (!reserva && "sistema".equals(Persona.voz(app))) ? Persona.prefs(app).getString("motor", "") : "";
        TextToSpeech.OnInitListener ouvinte = st -> {
            synchronized (Fala.class) {
                if (st != TextToSpeech.SUCCESS) {
                    pronta = false;
                    // o motor escolhido não iniciou: cai na voz padrão do Android, para não ficar calada
                    if (!reserva) { reserva = true; ultimaFalha = System.currentTimeMillis(); reiniciarInterno(); criar(app); }
                    return;
                }
                pronta = true;
                tts.setLanguage(new Locale("pt", "BR"));
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                float v = app.getSharedPreferences("modo_ia", Context.MODE_PRIVATE).getFloat("velocidade_voz", 1.2f);
                tts.setSpeechRate(v);
                for (String x : fila) tts.speak(x, TextToSpeech.QUEUE_ADD, null, "f" + System.nanoTime());
                fila.clear();
            }
        };
        tts = motor.isEmpty() ? new TextToSpeech(app, ouvinte) : new TextToSpeech(app, ouvinte, motor);
        try {
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { synchronized (Fala.class) { falhas = 0; } }
                @Override public void onError(String id) { new Thread(() -> aoFalhar(app)).start(); }
                @Override public void onError(String id, int code) { new Thread(() -> aoFalhar(app)).start(); }
            });
        } catch (Exception e) { /* nada */ }
    }

    /** O motor de voz falhou (não iniciou, morreu ou deu erro na síntese): religa e, se insistir, cai na voz padrão. */
    private static synchronized void aoFalhar(Context app) {
        falhas++;
        ultimaFalha = System.currentTimeMillis();
        if (falhas > 5) { reiniciarInterno(); return; }   // desiste de repetir, para não entrar em laço
        String t = ultimo;
        if (falhas >= 2 && !reserva) reserva = true;        // dois erros seguidos: cai na voz padrão do Android
        reiniciarInterno();
        // repete a última fala, já recriando a voz (religa a um motor recém-iniciado, ou à voz padrão)
        if (t != null && !t.trim().isEmpty()) falar(app, t);
    }

    /** Fecha a voz atual sem mexer na reserva nem na fila; a próxima fala recria. */
    private static void reiniciarInterno() {
        if (tts != null) try { tts.shutdown(); } catch (Exception e) { /* nada */ }
        tts = null;
        pronta = false;
    }

    /** Troca de voz (motor): a próxima fala cria a voz de novo; volta a tentar o motor escolhido. */
    static synchronized void reiniciar() {
        reiniciarInterno();
        reserva = false;
        falhas = 0;
    }

    /** As vozes (motores) instaladas no Android: {pacote, nome}. */
    static List<String[]> motores(Context c) {
        List<String[]> l = new ArrayList<>();
        TextToSpeech t = tts != null ? tts : new TextToSpeech(c.getApplicationContext(), st -> {});
        try { for (TextToSpeech.EngineInfo e : t.getEngines()) l.add(new String[]{e.name, e.label}); } catch (Exception e) { /* nada */ }
        if (t != tts) t.shutdown();
        return l;
    }

    /** 2.2: ainda falando (ou com fala esperando a voz ficar pronta)? A conversa com a voz espera acabar para ouvir de novo. */
    static synchronized boolean falando() { return (!pronta && !fila.isEmpty()) || (tts != null && pronta && tts.isSpeaking()); }

    static synchronized void calar() { if (tts != null) tts.stop(); fila.clear(); }

    static synchronized void velocidade(Context c, float v) {
        c.getSharedPreferences("modo_ia", Context.MODE_PRIVATE).edit().putFloat("velocidade_voz", v).apply();
        if (tts != null && pronta) tts.setSpeechRate(v);
    }

    /** Há um fone (com fio, Bluetooth ou USB) tocando o som agora? */
    static boolean comFone(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return false;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return true;
            }
        }
        return false;
    }
}
