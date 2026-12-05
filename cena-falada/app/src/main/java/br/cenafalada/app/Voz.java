package br.cenafalada.app;

import android.media.AudioAttributes;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** Voz do próprio app, para ler comentários da live sem depender do leitor de tela. */
final class Voz {
    private final MainActivity tela;
    private TextToSpeech tts;
    private boolean pronta;
    private float velocidade = 1.2f;

    Voz(MainActivity tela) { this.tela = tela; }

    void falar(String texto, double vel) {
        tela.runOnUiThread(() -> {
            velocidade = (float) vel;
            if (tts == null) {
                tts = new TextToSpeech(tela, st -> {
                    pronta = st == TextToSpeech.SUCCESS;
                    if (pronta) {
                        tts.setLanguage(new Locale("pt", "BR"));
                        tts.setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                        falarAgora(texto);
                    }
                });
                return;
            }
            if (pronta) falarAgora(texto);
        });
    }

    private void falarAgora(String texto) {
        tts.setSpeechRate(velocidade);
        tts.speak(texto, TextToSpeech.QUEUE_ADD, null, "c" + System.nanoTime());
    }

    void calar() { tela.runOnUiThread(() -> { if (tts != null) tts.stop(); }); }

    void soltar() { tela.runOnUiThread(() -> { if (tts != null) { tts.shutdown(); tts = null; pronta = false; } }); }
}
