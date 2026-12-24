package br.recadofalado.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import java.util.Locale;

/** A voz do sistema, no volume de alarme para ser ouvida mesmo com a mídia baixa. */
final class Voz {
    private TextToSpeech tts;
    private boolean pronta;
    private String espera;

    Voz(Context c) {
        tts = new TextToSpeech(c.getApplicationContext(), estado -> {
            if (estado != TextToSpeech.SUCCESS || tts == null) {
                Toast.makeText(c, "A voz do celular não respondeu.", Toast.LENGTH_LONG).show();
                return;
            }
            tts.setLanguage(new Locale("pt", "BR"));
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            pronta = true;
            if (espera != null) falar(espera);
        });
    }

    void falar(String texto) {
        if (!pronta) { espera = texto; return; }
        tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "recado");
    }

    void fechar() {
        if (tts != null) tts.shutdown();
        tts = null;
    }
}
