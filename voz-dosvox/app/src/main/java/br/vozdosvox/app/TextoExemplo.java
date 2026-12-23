package br.vozdosvox.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;

/** Frase que o botão "Ouvir um exemplo" dos ajustes do Android manda falar. */
public class TextoExemplo extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(TextToSpeech.LANG_AVAILABLE,
                new Intent().putExtra("sampleText", "Esta é a voz do DOSVOX, falando no seu celular."));
        finish();
    }
}
