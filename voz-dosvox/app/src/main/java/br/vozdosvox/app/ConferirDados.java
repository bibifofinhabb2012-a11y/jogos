package br.vozdosvox.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;

/** Resposta ao Android quando ele pergunta se a voz está instalada. */
public class ConferirDados extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean tem = Dados.garantir(this);
        ArrayList<String> sim = new ArrayList<>(), nao = new ArrayList<>();
        (tem ? sim : nao).add("por-BRA");
        Intent r = new Intent();
        r.putStringArrayListExtra(TextToSpeech.Engine.EXTRA_AVAILABLE_VOICES, sim);
        r.putStringArrayListExtra(TextToSpeech.Engine.EXTRA_UNAVAILABLE_VOICES, nao);
        setResult(tem ? TextToSpeech.Engine.CHECK_VOICE_DATA_PASS : TextToSpeech.Engine.CHECK_VOICE_DATA_FAIL, r);
        finish();
    }
}
