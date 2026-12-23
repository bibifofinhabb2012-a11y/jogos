package br.vozdosvox.app;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.util.Log;

/** A voz do DOSVOX como mecanismo de voz do Android (é o que o TalkBack usa). */
public class ServicoVoz extends TextToSpeechService {
    private volatile boolean parar;
    private Fala fala;
    private long versao;

    @Override
    protected int onIsLanguageAvailable(String lingua, String pais, String variante) {
        if (!"por".equals(lingua) && !"pt".equals(lingua)) return TextToSpeech.LANG_NOT_SUPPORTED;
        return "BRA".equals(pais) || "BR".equals(pais)
                ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_AVAILABLE;
    }

    @Override
    protected String[] onGetLanguage() {
        return new String[]{"por", "BRA", ""};
    }

    @Override
    protected int onLoadLanguage(String lingua, String pais, String variante) {
        return onIsLanguageAvailable(lingua, pais, variante);
    }

    @Override
    protected void onStop() {
        parar = true;
    }

    @Override
    protected synchronized void onSynthesizeText(SynthesisRequest pedido, SynthesisCallback saida) {
        parar = false;
        try {
            if (!Dados.garantir(this)) {
                saida.error(TextToSpeech.ERROR_NOT_INSTALLED_YET);
                return;
            }
            long atual = Dados.ajustes(this).getLong("carregada", 0);
            if (fala == null || atual != versao) {
                fala = new Fala(Dados.pasta(this));
                versao = atual;
            }
            boolean limpo = Dados.ajustes(this).getBoolean("limpo", false);
            int faixa = Dados.ajustes(this).getInt("faixa", 3);
            if (saida.start(Fala.taxa(limpo), AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) return;
            CharSequence texto = pedido.getCharSequenceText();
            fala.falar(texto == null ? "" : texto.toString(), faixa, limpo,
                    pedido.getSpeechRate() / 100f * Dados.ajustes(this).getInt("velocidade", 100) / 100f, pedido.getPitch() / 100f, som -> {
                        int max = saida.getMaxBufferSize();
                        for (int i = 0; i < som.length && !parar; i += max) {
                            if (saida.audioAvailable(som, i, Math.min(max, som.length - i)) != TextToSpeech.SUCCESS) {
                                return false;
                            }
                        }
                        return !parar;
                    });
            saida.done();
        } catch (Exception e) {
            Log.e("VozDosvox", "falha ao falar", e);
            saida.error();
        }
    }
}
