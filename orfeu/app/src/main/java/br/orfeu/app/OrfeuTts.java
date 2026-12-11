package br.orfeu.app;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * O Orfeu como mecanismo de voz do Android (Ajustes, Acessibilidade, Saída de texto para fala).
 * O TalkBack fala com a voz padrão do Orfeu; apps que escolhem voz veem todas as vozes da pessoa.
 * A velocidade e o tom do TalkBack somam aos ajustes da voz.
 */
public class OrfeuTts extends TextToSpeechService {
    private static volatile boolean mudou = true;
    static void vozesMudaram() { mudou = true; }

    private String vozPedida = null;

    @Override
    protected String[] onGetLanguage() { return new String[]{"por", "BRA", ""}; }

    @Override
    protected int onIsLanguageAvailable(String lang, String country, String variant) {
        if (lang == null) return TextToSpeech.LANG_NOT_SUPPORTED;
        String l = lang.toLowerCase(Locale.ROOT);
        if (l.startsWith("pt") || l.equals("por")) return "BRA".equalsIgnoreCase(country) || "BR".equalsIgnoreCase(country) ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_AVAILABLE;
        // as vozes em inglês do Orfeu também atendem inglês
        if (l.startsWith("en") || l.equals("eng")) return temVozEm("en") ? TextToSpeech.LANG_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED;
        return TextToSpeech.LANG_NOT_SUPPORTED;
    }

    private boolean temVozEm(String lingua) {
        for (JSONObject v : Vozes.comoLista(this)) {
            Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
            if (m != null && m.lingua.startsWith(lingua) && Modelos.baixado(this, m)) return true;
        }
        return false;
    }

    @Override
    protected int onLoadLanguage(String lang, String country, String variant) { return onIsLanguageAvailable(lang, country, variant); }

    @Override
    protected void onStop() { Motores.parar = true; }

    @Override
    public List<Voice> onGetVoices() {
        List<Voice> r = new ArrayList<>();
        for (JSONObject v : Vozes.comoLista(this)) {
            Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
            if (m == null || !Modelos.baixado(this, m)) continue;
            Set<String> feats = new HashSet<>();
            Locale loc = m.lingua.startsWith("pt") ? new Locale("pt", "BR") : Locale.US;
            r.add(new Voice("orfeu-" + v.optString("id"), loc, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, false, feats));
        }
        return r;
    }

    @Override
    public int onIsValidVoiceName(String nome) {
        if (nome != null && nome.startsWith("orfeu-") && Vozes.achar(this, nome.substring(6)) != null) return TextToSpeech.SUCCESS;
        return TextToSpeech.ERROR;
    }

    @Override
    public int onLoadVoice(String nome) {
        if (onIsValidVoiceName(nome) != TextToSpeech.SUCCESS) return TextToSpeech.ERROR;
        vozPedida = nome.substring(6);
        return TextToSpeech.SUCCESS;
    }

    @Override
    public String onGetDefaultVoiceNameFor(String lang, String country, String variant) {
        String p = Vozes.padrao(this);
        return p.isEmpty() ? null : "orfeu-" + p;
    }

    @Override
    protected void onSynthesizeText(SynthesisRequest req, SynthesisCallback cb) {
        String texto = req.getCharSequenceText() != null ? req.getCharSequenceText().toString() : req.getText();
        String id = null;
        String nomeVoz = req.getVoiceName();
        if (nomeVoz != null && nomeVoz.startsWith("orfeu-")) id = nomeVoz.substring(6);
        // o TalkBack pede pela língua: usa a voz padrão (ou uma em inglês, se pediu inglês)
        if (id == null || Vozes.achar(this, id) == null) {
            id = Vozes.padrao(this);
            String l = req.getLanguage() == null ? "" : req.getLanguage().toLowerCase(Locale.ROOT);
            if (l.startsWith("en") && !l.isEmpty()) {
                String en = getSharedPreferences("orfeu", 0).getString("padrao_en", "");
                if (!en.isEmpty() && Vozes.achar(this, en) != null) id = en;
            }
        }
        JSONObject voz = id == null ? null : Vozes.achar(this, id);
        if (voz == null) { cb.error(TextToSpeech.ERROR_NOT_INSTALLED_YET); return; }
        if (texto == null || texto.trim().isEmpty()) {
            try { int t = Motores.taxa(this, voz); cb.start(t, AudioFormat.ENCODING_PCM_16BIT, 1); cb.done(); } catch (Exception e) { cb.error(); }
            return;
        }
        final boolean[] comecou = {false};
        try {
            Motores.falar(this, voz, texto, req.getSpeechRate(), req.getPitch(), (pcm, taxa) -> {
                if (!comecou[0]) {
                    if (cb.start(taxa, AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) return false;
                    comecou[0] = true;
                }
                byte[] b = Audio.pcm16(pcm);
                int max = cb.getMaxBufferSize();
                for (int o = 0; o < b.length; o += max) {
                    if (cb.audioAvailable(b, o, Math.min(max, b.length - o)) != TextToSpeech.SUCCESS) return false;
                }
                return true;
            });
            if (!comecou[0]) { int t = Motores.taxa(this, voz); cb.start(t, AudioFormat.ENCODING_PCM_16BIT, 1); }
            cb.done();
        } catch (Exception e) {
            // 0.7: a síntese falhou — solta o motor para a próxima fala recarregá-lo do zero.
            // Recupera um motor nativo que ficou em estado ruim depois de um tempo (ou de pouca memória),
            // para o Orfeu não parar de responder até reiniciar o app.
            try { Motores.soltar(); } catch (Throwable t) { /* nada */ }
            if (!comecou[0]) cb.error(TextToSpeech.ERROR_SYNTHESIS); else cb.done();
        }
    }
}
