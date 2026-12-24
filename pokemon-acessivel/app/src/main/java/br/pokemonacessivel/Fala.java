package br.pokemonacessivel;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** A voz do app: qualquer mecanismo e voz do Android, com velocidade e tom. */
final class Fala {
    private final Context c;
    private final Ajustes aj;
    private TextToSpeech tts;
    private boolean pronta;
    private String depois; // pedido antes de o mecanismo abrir

    Fala(Context c, Ajustes aj) {
        this.c = c;
        this.aj = aj;
        abrir();
    }

    void abrir() {
        if (tts != null) tts.shutdown();
        pronta = false;
        tts = new TextToSpeech(c, s -> {
            pronta = s == TextToSpeech.SUCCESS;
            if (!pronta) return;
            aplicar();
            if (depois != null) dizer(depois, true, true);
            depois = null;
        }, aj.motorVoz);
    }

    void aplicar() {
        if (!pronta) return;
        tts.setSpeechRate(aj.velocidadeVoz);
        tts.setPitch(aj.tomVoz);
    }

    boolean pronta() {
        return pronta;
    }

    void dizer(String s, boolean portugues, boolean cortar) {
        if (!pronta) {
            depois = s;
            return;
        }
        Voice escolhida = portugues && aj.vozNome != null ? voz(aj.vozNome) : null;
        if (escolhida != null) tts.setVoice(escolhida);
        else tts.setLanguage(portugues ? new Locale("pt", "BR") : new Locale("es", "ES"));
        tts.speak(s, cortar ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "f");
    }

    void calar() {
        if (pronta) tts.stop();
    }

    void fechar() {
        tts.shutdown();
    }

    List<TextToSpeech.EngineInfo> motores() {
        return tts.getEngines();
    }

    /** Vozes do mecanismo atual, as em português; se não houver, todas. */
    List<String> vozes() {
        List<String> pt = new ArrayList<>(), todas = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) {
                todas.add(v.getName());
                if (v.getLocale().getLanguage().startsWith("p")) pt.add(v.getName());
            }
        } catch (RuntimeException e) { // há mecanismo que não lista as vozes
            return todas;
        }
        Collections.sort(pt);
        Collections.sort(todas);
        return pt.isEmpty() ? todas : pt;
    }

    private Voice voz(String nome) {
        try {
            for (Voice v : tts.getVoices()) if (v.getName().equals(nome)) return v;
        } catch (RuntimeException ignorado) {
        }
        return null;
    }
}
