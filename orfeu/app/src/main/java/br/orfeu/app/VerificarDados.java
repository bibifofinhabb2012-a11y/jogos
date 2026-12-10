package br.orfeu.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;

/** O Android pergunta se o mecanismo tem vozes. */
public class VerificarDados extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ArrayList<String> tem = new ArrayList<>(), falta = new ArrayList<>();
        if (!Vozes.padrao(this).isEmpty()) tem.add("por-BRA"); else falta.add("por-BRA");
        Intent r = new Intent();
        r.putStringArrayListExtra(TextToSpeech.Engine.EXTRA_AVAILABLE_VOICES, tem);
        r.putStringArrayListExtra(TextToSpeech.Engine.EXTRA_UNAVAILABLE_VOICES, falta);
        setResult(tem.isEmpty() ? TextToSpeech.Engine.CHECK_VOICE_DATA_FAIL : TextToSpeech.Engine.CHECK_VOICE_DATA_PASS, r);
        finish();
    }
}
