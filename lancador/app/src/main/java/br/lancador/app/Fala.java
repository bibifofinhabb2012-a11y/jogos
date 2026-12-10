package br.lancador.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Voz própria do Lançador (1.5), para falar de fora de uma janela: o ajudante (botões sem nome,
 * agente), rotinas, anúncios no fone, quem está ligando. Usa o volume do leitor de tela (acessibilidade), para não
 * ficar mais alto nem mais baixo que o TalkBack. Dentro das janelas do Lançador, o texto vai pelo próprio leitor.
 */
final class Fala {
    private Fala() {}

    private static TextToSpeech tts;
    private static boolean pronta = false;
    private static final List<String> fila = new ArrayList<>();

    static synchronized void falar(Context c, String t) { falar(c, t, false); }

    /** interromper: corta o que estava falando (como uma resposta nova do agente). */
    static synchronized void falar(Context c, String t, boolean interromper) {
        if (t == null || t.trim().isEmpty()) return;
        if (tts == null) {
            Context app = c.getApplicationContext();
            String motor = "sistema".equals(Persona.voz(app)) ? Persona.prefs(app).getString("motor", "") : "";
            TextToSpeech.OnInitListener ouvinte = st -> {
                synchronized (Fala.class) {
                    pronta = st == TextToSpeech.SUCCESS;
                    if (!pronta) return;
                    tts.setLanguage(new Locale("pt", "BR"));
                    tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                    float v = c.getSharedPreferences("modo_ia", Context.MODE_PRIVATE).getFloat("velocidade_voz", 1.2f);
                    tts.setSpeechRate(v);
                    for (String x : fila) tts.speak(x, TextToSpeech.QUEUE_ADD, null, "f" + System.nanoTime());
                    fila.clear();
                }
            };
            tts = motor.isEmpty() ? new TextToSpeech(app, ouvinte) : new TextToSpeech(app, ouvinte, motor);
        }
        if (!pronta) { if (interromper) fila.clear(); fila.add(t); return; }
        tts.speak(t, interromper ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "f" + System.nanoTime());
    }

    /** Troca de voz (motor): a próxima fala cria a voz de novo. */
    static synchronized void reiniciar() {
        if (tts != null) try { tts.shutdown(); } catch (Exception e) { /* nada */ }
        tts = null;
        pronta = false;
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
