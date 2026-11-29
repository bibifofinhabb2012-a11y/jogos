package br.estudiosubliminal.app;

import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;

/**
 * Voz do Android (TextToSpeech). Transforma cada afirmação num arquivo WAV e devolve
 * à página em base64, por window.vozPronta(id, dados) ou window.vozErro(id, motivo).
 */
public class Fala implements TextToSpeech.OnInitListener {
    private static final Locale PT_BR = new Locale("pt", "BR");
    private final MainActivity tela;
    private final TextToSpeech tts;
    private volatile boolean pronto;

    Fala(MainActivity tela) {
        this.tela = tela;
        this.tts = new TextToSpeech(tela.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        pronto = status == TextToSpeech.SUCCESS;
        if (pronto) {
            tts.setLanguage(PT_BR);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { terminou(id, null); }
                @Override @SuppressWarnings("deprecation") public void onError(String id) { terminou(id, "a voz do aparelho falhou"); }
                @Override public void onError(String id, int codigo) { terminou(id, "a voz do aparelho falhou (código " + codigo + ")"); }
            });
        }
        tela.js("window.ttsPronto && window.ttsPronto(" + pronto + ")");
    }

    boolean pronto() { return pronto; }

    private File arquivo(String id) {
        return new File(tela.getCacheDir(), "voz-" + id.replaceAll("[^A-Za-z0-9_-]", "_") + ".wav");
    }

    private void terminou(String id, String erro) {
        if (id == null || id.startsWith("teste")) return;
        File f = arquivo(id);
        String idJs = JSONObject.quote(id);
        if (erro == null) {
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) f.length()];
                int lido = 0;
                while (lido < b.length) {
                    int n = in.read(b, lido, b.length - lido);
                    if (n < 0) break;
                    lido += n;
                }
                String b64 = Base64.encodeToString(b, 0, lido, Base64.NO_WRAP);
                tela.js("window.vozPronta && window.vozPronta(" + idJs + ",'" + b64 + "')");
            } catch (Exception e) {
                tela.js("window.vozErro && window.vozErro(" + idJs + "," + JSONObject.quote("não consegui ler o áudio da voz") + ")");
            }
        } else {
            tela.js("window.vozErro && window.vozErro(" + idJs + "," + JSONObject.quote(erro) + ")");
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Lista as vozes instaladas: nome, idioma (código), idioma por extenso, se precisa de internet. */
    String vozes() {
        JSONArray a = new JSONArray();
        if (!pronto) return a.toString();
        try {
            Set<Voice> vs = tts.getVoices();
            if (vs == null) return a.toString();
            for (Voice v : vs) {
                Set<String> rec = v.getFeatures();
                if (rec != null && rec.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                JSONObject o = new JSONObject();
                Locale l = v.getLocale();
                o.put("nome", v.getName());
                o.put("idioma", l.toLanguageTag());
                o.put("idiomaNome", l.getDisplayName(PT_BR));
                o.put("rede", v.isNetworkConnectionRequired());
                o.put("qualidade", v.getQuality());
                a.put(o);
            }
        } catch (Exception e) { /* motor sem lista de vozes */ }
        return a.toString();
    }

    private void ajustar(String voz, float velocidade, float tom) {
        boolean achou = false;
        if (voz != null && !voz.isEmpty()) {
            try {
                for (Voice v : tts.getVoices()) {
                    if (v.getName().equals(voz)) { tts.setVoice(v); achou = true; break; }
                }
            } catch (Exception e) { /* sem lista */ }
        }
        if (!achou) tts.setLanguage(PT_BR);
        tts.setSpeechRate(velocidade);
        tts.setPitch(tom);
    }

    /** Começa a gerar o áudio de uma frase. A resposta chega depois, por vozPronta ou vozErro. */
    synchronized boolean sintetizar(String id, String texto, String voz, float velocidade, float tom) {
        if (!pronto) return false;
        ajustar(voz, velocidade, tom);
        Bundle p = new Bundle();
        p.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
        return tts.synthesizeToFile(texto, p, arquivo(id), id) == TextToSpeech.SUCCESS;
    }

    /** Fala em voz alta, só para testar a voz escolhida. */
    synchronized void falar(String texto, String voz, float velocidade, float tom) {
        if (!pronto) return;
        ajustar(voz, velocidade, tom);
        Bundle p = new Bundle();
        tts.speak(texto, TextToSpeech.QUEUE_FLUSH, p, "teste" + System.currentTimeMillis());
    }

    void parar() { if (pronto) tts.stop(); }

    void desligar() { tts.shutdown(); }
}
